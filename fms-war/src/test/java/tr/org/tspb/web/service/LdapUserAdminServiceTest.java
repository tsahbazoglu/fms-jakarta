package tr.org.tspb.web.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static tr.org.tspb.constants.ProjectConstants.LDAP_ADMIN;
import static tr.org.tspb.constants.ProjectConstants.LDAP_ROLES_DN;
import static tr.org.tspb.constants.ProjectConstants.LDAP_USERS_DN;
import static tr.org.tspb.constants.ProjectConstants.LDAP_WHATISIT;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.junit.Before;
import org.junit.Test;
import tr.org.tspb.datamodel.pojo.MyLdapUser;
import tr.org.tspb.service.LdapUserAdminService;
import tr.org.tspb.service.LdapUserAdminService.LdapAdminException;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

public class LdapUserAdminServiceTest {

    private InMemoryLdapGateway gateway;
    private LdapUserAdminService service;

    @Before
    public void setUp() {
        gateway = new InMemoryLdapGateway();
        gateway.definedRoles.addAll(Arrays.asList("architect", "member", "viewer"));

        Document ldapProps = new Document()
                .append(LDAP_ADMIN, "cn=admin,dc=example,dc=com")
                .append(LDAP_WHATISIT, "secret")
                .append("LDAP_URL", "ldap://localhost:389")
                .append(LDAP_USERS_DN, "ou=Users,dc=example,dc=com")
                .append(LDAP_ROLES_DN, "ou=Roles,dc=example,dc=com");

        MongoDbUtilIntr mongoProxy = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> {
                    if ("findOne".equals(method.getName())) {
                        return ldapProps;
                    }
                    return null;
                });

        service = new LdapUserAdminService(mongoProxy, gateway);
    }

    @Test
    public void createUser_generatesPasswordAndAssignsRoles() throws Exception {
        Map<String, Object> created = service.createUser(
                "jdoe", "Jane", "Doe", "jane@example.com", null, Arrays.asList("member", "viewer"));

        assertEquals("jdoe", created.get("uid"));
        assertEquals("jane@example.com", created.get("email"));
        assertEquals(Arrays.asList("member", "viewer"), created.get("roles"));
        assertEquals(Boolean.TRUE, created.get("passwordGenerated"));
        assertNotNull(gateway.passwords.get("jdoe"));
        assertFalse(gateway.passwords.get("jdoe").isBlank());
    }

    @Test
    public void createUser_rejectsDuplicateUid() throws Exception {
        service.createUser("jdoe", "Jane", "Doe", "jane@example.com", "Pass123!", Collections.emptyList());
        try {
            service.createUser("jdoe", "Jane", "Doe", "jane@example.com", "Pass123!", Collections.emptyList());
            fail("Expected duplicate LdapException");
        } catch (LdapAdminException ex) {
            assertEquals("USER_ALREADY_EXISTS", ex.getCode());
        }
    }

    @Test
    public void createUser_rejectsUnsafeUidCharacters() throws Exception {
        try {
            service.createUser("bad)(uid=*", "Bad", "User", "bad@example.com", "Pass123!", null);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException ex) {
            assertTrue(ex.getMessage().contains("uid"));
        }
    }

    @Test
    public void getUser_returnsNullWhenMissing() throws Exception {
        assertNull(service.getUser("ghost"));
    }

    @Test
    public void addAndRemoveUserRoles_updatesMembership() throws Exception {
        service.createUser("alice", "Alice", "Smith", "alice@example.com", "Pass123!", Collections.singletonList("viewer"));

        List<String> afterAdd = service.addUserRoles("alice", Collections.singletonList("member"));
        assertEquals(Arrays.asList("member", "viewer"), afterAdd);

        List<String> afterRemove = service.removeUserRoles("alice", Collections.singletonList("viewer"));
        assertEquals(Collections.singletonList("member"), afterRemove);
    }

    @Test
    public void resetUserPassword_supportsExplicitAndGeneratedPasswords() throws Exception {
        service.createUser("bob", "Bob", "Jones", "bob@example.com", "Initial1!", null);

        boolean explicit = service.resetUserPassword("bob", "CustomNew1!");
        assertFalse(explicit);
        assertEquals("CustomNew1!", gateway.passwords.get("bob"));

        boolean generated = service.resetUserPassword("bob", "");
        assertTrue(generated);
        assertNotNull(gateway.passwords.get("bob"));
        assertFalse("CustomNew1!".equals(gateway.passwords.get("bob")));
    }

    @Test
    public void listAllRoles_returnsSortedDistinctRoles() throws Exception {
        List<String> roles = service.listAllRoles();
        assertEquals(Arrays.asList("architect", "member", "viewer"), roles);
    }

    private static class InMemoryLdapGateway implements LdapUserAdminService.LdapGateway {
        final Map<String, MyLdapUser> users = new HashMap<>();
        final Map<String, String> passwords = new HashMap<>();
        final Map<String, Set<String>> userRoles = new HashMap<>();
        final Set<String> definedRoles = new LinkedHashSet<>();

        @Override
        public MyLdapUser findUserByUid(LdapUserAdminService.LdapConfig config, String uid) {
            return users.get(uid);
        }

        @Override
        public void createUser(LdapUserAdminService.LdapConfig config, String uid, String firstName,
                               String lastName, String email, String password) {
            MyLdapUser user = new MyLdapUser();
            user.setUid(uid);
            user.setEmail(email);
            users.put(uid, user);
            passwords.put(uid, password);
            userRoles.put(uid, new LinkedHashSet<>());
        }

        @Override
        public List<String> listAllRoles(LdapUserAdminService.LdapConfig config) {
            return new ArrayList<>(definedRoles);
        }

        @Override
        public List<String> getRolesByUsername(LdapUserAdminService.LdapConfig config, String uid) {
            return new ArrayList<>(userRoles.getOrDefault(uid, Collections.emptySet()));
        }

        @Override
        public boolean roleExists(LdapUserAdminService.LdapConfig config, String role) {
            return definedRoles.contains(role);
        }

        @Override
        public void addUserToRoles(LdapUserAdminService.LdapConfig config, String uid, List<String> roles) {
            userRoles.computeIfAbsent(uid, k -> new LinkedHashSet<>()).addAll(roles);
        }

        @Override
        public void removeUserFromRoles(LdapUserAdminService.LdapConfig config, String uid, List<String> roles) {
            userRoles.computeIfAbsent(uid, k -> new LinkedHashSet<>()).removeAll(roles);
        }

        @Override
        public void updatePassword(LdapUserAdminService.LdapConfig config, String uid, String newPassword) {
            passwords.put(uid, newPassword);
        }
    }
}
