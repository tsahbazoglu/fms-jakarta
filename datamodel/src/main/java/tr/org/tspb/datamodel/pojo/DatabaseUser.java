package tr.org.tspb.datamodel.pojo;

import org.bson.Document;
import org.bson.types.ObjectId;
import static tr.org.tspb.constants.ProjectConstants.MEMBER_TYPE;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.NAME;

/**
 *
 * @author Telman Şahbazoğlu
 */
public class DatabaseUser {

    private final ObjectId objectId;
    private final String ldapUID;
    private final String memberType;
    private final String name;

    public DatabaseUser() {
        this.objectId = null;
        this.ldapUID = null;
        this.name = null;
        this.memberType = null;
    }

    public DatabaseUser(Document bsonObject, String usernameField) {
        if (bsonObject == null) {
            this.objectId = null;
            this.ldapUID = null;
            this.name = null;
            this.memberType = null;
        } else {
            this.objectId = (ObjectId) bsonObject.get(MONGO_ID);
            Object usernameVal = bsonObject.get(usernameField);
            this.ldapUID = usernameVal != null ? usernameVal.toString() : null;
            this.name = (String) bsonObject.get(NAME);
            this.memberType = bsonObject.getString(MEMBER_TYPE);
        }
    }

    public ObjectId getObjectId() {
        return objectId;
    }

    public String getLdapUID() {
        return ldapUID;
    }

    public String getName() {
        return name;
    }

    public boolean notFound() {
        return objectId == null;
    }

    /**
     * @return the memberType
     */
    public String getMemberType() {
        return memberType;
    }
}
