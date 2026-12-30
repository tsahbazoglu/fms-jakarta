package tr.org.tspb.common.services;

import static tr.org.tspb.constants.ProjectConstants.CONFIG_DB;
import static tr.org.tspb.constants.ProjectConstants.FORM_KEY;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;

import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import tr.org.tspb.datamodel.dao.TagLogin;
import tr.org.tspb.datamodel.pojo.DatabaseUser;
import tr.org.tspb.datamodel.pojo.UserDetail;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Stateless, JSF-free service encapsulating MongoDB user-profile lookup,
 * login timestamp/IP auditing, and e-signature delegation resolution.
 */
@ApplicationScoped
public class UserProfileService implements Serializable {

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    public UserProfileService() {
    }

    /** Constructor for unit testing. */
    public UserProfileService(MongoDbUtilIntr mongoDbUtil) {
        this.mongoDbUtil = mongoDbUtil;
    }

    /**
     * Read-only lookup of the member document for {@code lookupKey} (used by REST {@code /api/v1/me}
     * and JSF session flows without stamping login timestamps).
     */
    public Document resolveMemberRecord(String lookupKey) {
        if (mongoDbUtil == null || lookupKey == null || lookupKey.isBlank()) {
            return null;
        }
        Document memberDoc = mongoDbUtil.findUserOne(lookupKey);
        if (memberDoc != null) {
            return memberDoc;
        }
        Document props = mongoDbUtil.findOne(CONFIG_DB, "properties", new Document(FORM_KEY, "product"));
        if (props != null && props.get("LOGIN") instanceof Document loginDoc) {
            TagLogin tagLogin = new TagLogin(loginDoc);
            if (tagLogin.getDb() != null && tagLogin.getTable() != null && tagLogin.getUsernanmeField() != null) {
                return mongoDbUtil.findOne(
                        tagLogin.getDb(),
                        tagLogin.getTable(),
                        new Document(tagLogin.getUsernanmeField(), lookupKey));
            }
        }
        return null;
    }

    /**
     * Resolves the member document for {@code memberLookupKey}, stamps {@code lastLoginTime}
     * and {@code lastLoginIP}, and returns a {@link DatabaseUser} (or {@code null} if not found).
     */
    public DatabaseUser findAndStampLoginUser(
            String loginDB,
            String loginTable,
            String loginUsernameField,
            String memberLookupKey,
            String remoteAddr) {
        if (memberLookupKey == null || loginUsernameField == null) {
            return null;
        }
        Document query = new Document(loginUsernameField, memberLookupKey);
        Document memberDbo = mongoDbUtil.findUserOne(memberLookupKey);

        if (memberDbo == null && loginDB != null && loginTable != null) {
            memberDbo = mongoDbUtil.findOne(loginDB, loginTable, query);
        }
        if (memberDbo == null) {
            return null;
        }

        memberDbo.append("lastLoginTime", new Date());
        memberDbo.append("lastLoginIP", remoteAddr);
        mongoDbUtil.updateOne(loginDB, loginTable, query, memberDbo);

        return new DatabaseUser(memberDbo, loginUsernameField);
    }

    /**
     * Loads e-signature delegation records for a member.
     */
    @SuppressWarnings("unchecked")
    public List<UserDetail.EimzaPersonel> resolveDelegations(
            DatabaseUser member,
            String delegateDB,
            String delegateTable,
            String delegatedField,
            String delegatingField,
            Map delegateInitialSearch,
            String loginDB,
            String loginTable) {
        if (member == null || member.getObjectId() == null
                || delegateDB == null || delegateTable == null
                || delegatedField == null || delegatingField == null) {
            return Collections.emptyList();
        }

        Document query = delegateInitialSearch != null
                ? new Document(delegateInitialSearch)
                : new Document();
        query.append(delegatedField, member.getObjectId());

        List<Document> eimzaInfo = mongoDbUtil.find(delegateDB, delegateTable, query);
        if (eimzaInfo == null || eimzaInfo.isEmpty()) {
            return Collections.emptyList();
        }

        List<UserDetail.EimzaPersonel> listOfEligible = new ArrayList<>(eimzaInfo.size());
        for (Document delegationRecord : eimzaInfo) {
            Document delegatedFieldRecord = mongoDbUtil.findOne(
                    loginDB,
                    loginTable,
                    Filters.eq(MONGO_ID, delegationRecord.get(delegatedField, ObjectId.class)));

            UserDetail.EimzaPersonel eimzaPersonel = new UserDetail().new EimzaPersonel(
                    delegationRecord,
                    delegatedFieldRecord,
                    delegatedField,
                    delegatingField);
            listOfEligible.add(eimzaPersonel);
        }
        return listOfEligible;
    }
}
