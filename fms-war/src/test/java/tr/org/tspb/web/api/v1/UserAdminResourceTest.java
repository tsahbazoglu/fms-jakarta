package tr.org.tspb.web.api.v1;

import static org.junit.Assert.assertEquals;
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
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.LdapPasswordResetRequest;
import tr.org.tspb.web.api.v1.dto.LdapRolesRequest;
import tr.org.tspb.web.api.v1.dto.LdapUserCreateRequest;
import tr.org.tspb.web.context.ApiUserContext;

public class UserAdminResourceTest {

    private LdapUserAdminService service;

    @Before
    public void setUp() {
        Document ldapProps = new Document()
                .append(LDAP_ADMIN, "cn=admin,dc=example,dc=com")
                .append(LDAP_WHATISIT, "secret")
                .append("LDAP_URL", "ldap://localhost:389")
                .append(LDAP_USERS_DN, "ou=Users,dc=example,dc=com")
                .append(LDAP_ROLES_DN, "ou=Roles,dc=example,dc=com");

        MongoDbUtilIntr mongoProxy = (MongoDbUtilIntr) Proxy.newProxyInstance(
                MongoDbUtilIntr.class.getClassLoader(),
                new Class<?>[]{MongoDbUtilIntr.class},
                (proxy, method, args) -> "findOne".equals(method.getName()) ? ldapProps : null);

        service = new LdapUserAdminService(mongoProxy, new StubGateway());
    }

    @Test
    public void listAllRoles_rejectsUnauthenticatedWith401() {
        UserAdminResource resource = new UserAdminResource(contextFor(null, Collections.emptySet()), service);
        try {
            resource.listAllRoles();
            fail("Expected 401");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }

    @Test
    public void listAllRoles_rejectsNonAdminWith403() {
        UserAdminResource resource = new UserAdminResource(contextFor("regularUser", Set.of("member")), service);
        try {
            resource.listAllRoles();
            fail("Expected 403");
        } catch (ApiException ex) {
            assertEquals(403, ex.getStatus());
        }
    }

    @Test
    public void adminFlow_createGetRolesAndResetPassword() {
        UserAdminResource resource = new UserAdminResource(contextFor("adminUser", Set.of("architect")), service);

        LdapUserCreateRequest createReq = new LdapUserCreateRequest();
        createReq.setUid("u100");
        createReq.setFirstName("Test");
        createReq.setLastName("User");
        createReq.setEmail("u100@example.com");
        createReq.setRoles(Collections.singletonList("viewer"));

        Map<String, Object> created = resource.createUser(createReq);
        assertEquals("u100", created.get("uid"));
        assertEquals(Collections.singletonList("viewer"), created.get("roles"));

        LdapRolesRequest rolesReq = new LdapRolesRequest();
        rolesReq.setRoles(Collections.singletonList("member"));
        Map<String, Object> added = resource.addUserRoles("u100", rolesReq);
        assertEquals(Arrays.asList("member", "viewer"), added.get("roles"));

        Map<String, Object> removed = resource.removeUserRole("u100", "viewer");
        assertEquals(Collections.singletonList("member"), removed.get("roles"));

        LdapPasswordResetRequest resetReq = new LdapPasswordResetRequest();
        resetReq.setNewPassword("NewPass#2026");
        Map<String, Object> reset = resource.resetPassword("u100", resetReq);
        assertEquals("UPDATED", reset.get("status"));
        assertEquals(Boolean.FALSE, reset.get("passwordGenerated"));
    }

    @Test
    public void getUser_returns404WhenUserMissing() {
        UserAdminResource resource = new UserAdminResource(contextFor("adminUser", Set.of("admin")), service);
        try {
            resource.getUser("nonexistent");
            fail("Expected 404");
        } catch (ApiException ex) {
            assertEquals(404, ex.getStatus());
        }
    }

    private static ApiUserContext contextFor(String username, Set<String> roles) {
        return new ApiUserContext() {
            @Override
            public boolean isAuthenticated() {
                return username != null && !username.isBlank();
            }

            @Override
            public String getUsername() {
                return username;
            }

            @Override
            public Set<String> getRoles() {
                return roles;
            }

            @Override
            public boolean hasRole(String role) {
                return roles.contains(role);
            }
        };
    }

    private static class StubGateway implements LdapUserAdminService.LdapGateway {
        final Map<String, MyLdapUser> users = new HashMap<>();
        final Map<String, Set<String>> userRoles = new HashMap<>();
        final Set<String> definedRoles = new LinkedHashSet<>(Arrays.asList("architect", "member", "viewer"));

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
            // no-op
        }
    }
}
