package tr.org.tspb.web.service;

import static org.junit.Assert.*;
import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.OPERATOR_LDAP_UID;

import java.lang.reflect.Proxy;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.Test;
import tr.org.tspb.service.RecordVersionService;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class RecordVersionServiceTest {

    @Test
    public void listsSanitizedVersionSnapshots() {
        ObjectId recordId = new ObjectId();
        ObjectId versionId = new ObjectId();
        Date now = new Date();

        Document versionDoc = new Document()
                .append(MONGO_ID, versionId)
                .append("revison", 3L)
                .append("date", now)
                .append(OPERATOR_LDAP_UID, "alice")
                .append("ip", "10.0.0.1")
                .append("record_type", "balanceSheet")
                .append(RecordVersionService.MASTER_RECORD, new Document(MONGO_ID, recordId).append("amount", 100));

        MongoDbUtilIntr fakeMongo = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> "find".equals(method.getName()) ? List.of(versionDoc) : null);

        RecordVersionService service = new RecordVersionService(fakeMongo);
        List<Map<String, Object>> versions = service.listVersions("uysdb", "v_coll", recordId, 20);

        assertEquals(1, versions.size());
        assertEquals(versionId.toHexString(), versions.get(0).get("versionId"));
        assertEquals(3L, versions.get(0).get("revision"));
        assertEquals("alice", versions.get(0).get("operator"));
        @SuppressWarnings("unchecked")
        Map<String, Object> snapshot = (Map<String, Object>) versions.get(0).get("snapshot");
        assertEquals(recordId.toHexString(), snapshot.get(MONGO_ID));
    }
}
