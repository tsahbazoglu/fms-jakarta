package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.CONFIG_DB;
import static tr.org.tspb.constants.ProjectConstants.FORM_KEY;
import static tr.org.tspb.constants.ProjectConstants.LDAP_ADMIN;
import static tr.org.tspb.constants.ProjectConstants.LDAP_ROLES_DN;
import static tr.org.tspb.constants.ProjectConstants.LDAP_USERS_DN;
import static tr.org.tspb.constants.ProjectConstants.LDAP_WHATISIT;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.Serializable;
import java.security.SecureRandom;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.ModificationItem;
import javax.naming.directory.SearchControls;
import javax.naming.directory.SearchResult;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.datamodel.pojo.MyLdapUser;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Stateless, JSF-free LDAP user and role administration service extracted from
 * {@code LoginController} / {@code LdapService}.
 * <p>
 * Loads LDAP connection metadata directly from {@code configdb.properties}
 * ({@code formKey="product"}) without requiring an HTTP session or {@code FacesContext}.
 */
@ApplicationScoped
public class LdapUserAdminService implements Serializable {

    private static final Logger LOGGER = LoggerFactory.getLogger(LdapUserAdminService.class);

    private static final String PROPERTIES_COLLECTION = "properties";
    private static final String PRODUCT_KEY = "product";
    private static final String LDAP_URL_KEY = "LDAP_URL";

    private static final String ATTR_UID = "uid";
    private static final String ATTR_CN = "cn";
    private static final String ATTR_GIVEN_NAME = "givenName";
    private static final String ATTR_SN = "sn";
    private static final String ATTR_MAIL = "mail";
    private static final String ATTR_PASSWORD = "userPassword";
    private static final String ATTR_UNIQUE_MEMBER = "uniqueMember";

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[a-zA-Z0-9._@\\-]{1,128}$");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String LOWER = "abcdefghjkmnpqrstuvwxyz";
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String DIGITS = "23456789";
    private static final String SPECIALS = "!@#%*?+-";

    public static class LdapAdminException extends Exception {
        private final String code;

        public LdapAdminException(String code) {
            super(code);
            this.code = code;
        }

        public LdapAdminException(String code, Throwable cause) {
            super(code, cause);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    private final transient LdapGateway ldapGateway;

    public LdapUserAdminService() {
        this.ldapGateway = new JndiLdapGateway();
    }

    /** Constructor for deterministic unit testing without a live LDAP directory. */
    public LdapUserAdminService(MongoDbUtilIntr mongoDbUtil, LdapGateway ldapGateway) {
        this.mongoDbUtil = mongoDbUtil;
        this.ldapGateway = ldapGateway != null ? ldapGateway : new JndiLdapGateway();
    }

    /**
     * Looks up an LDAP user and their assigned roles.
     *
     * @return user summary map ({@code uid}, {@code email}, {@code roles}), or {@code null} if not found
     */
    public Map<String, Object> getUser(String uid) throws LdapAdminException {
        String cleanUid = requireSafeIdentifier(uid, "uid");
        LdapConfig config = loadConfig();
        MyLdapUser user = ldapGateway.findUserByUid(config, cleanUid);
        if (user == null) {
            return null;
        }
        List<String> roles = ldapGateway.getRolesByUsername(config, cleanUid);
        return toUserSummary(user, roles, null);
    }

    /**
     * Creates a new LDAP user and optionally assigns roles.
     * If {@code password} is null or blank, a strong random password is generated.
     */
    public Map<String, Object> createUser(String uid,
                                          String firstName,
                                          String lastName,
                                          String email,
                                          String password,
                                          List<String> roles) throws LdapAdminException {
        String cleanUid = requireSafeIdentifier(uid, "uid");
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("Geçerli bir e-posta adresi gereklidir.");
        }
        List<String> normalizedRoles = normalizeIdentifiers(roles, "role");

        LdapConfig config = loadConfig();
        MyLdapUser existing = ldapGateway.findUserByUid(config, cleanUid);
        if (existing != null) {
            throw new LdapAdminException("USER_ALREADY_EXISTS");
        }

        boolean generated = (password == null || password.isBlank());
        String effectivePassword = generated
                ? generateStrongPassword()
                : password;

        ldapGateway.createUser(config, cleanUid, firstName, lastName, email.trim(), effectivePassword);

        if (!normalizedRoles.isEmpty()) {
            for (String role : normalizedRoles) {
                if (!ldapGateway.roleExists(config, role)) {
                    throw new LdapAdminException("ROLE_NOT_FOUND:" + role);
                }
            }
            ldapGateway.addUserToRoles(config, cleanUid, normalizedRoles);
        }

        List<String> assignedRoles = ldapGateway.getRolesByUsername(config, cleanUid);
        MyLdapUser created = new MyLdapUser();
        created.setUid(cleanUid);
        created.setEmail(email.trim());
        LOGGER.info("LDAP user [{}] created (roles={})", cleanUid, assignedRoles.size());
        return toUserSummary(created, assignedRoles, generated);
    }

    /**
     * Lists all role names (CNs) defined in LDAP.
     */
    public List<String> listAllRoles() throws LdapAdminException {
        LdapConfig config = loadConfig();
        List<String> roles = new ArrayList<>(new LinkedHashSet<>(ldapGateway.listAllRoles(config)));
        Collections.sort(roles);
        return roles;
    }

    /**
     * Returns the roles currently assigned to the specified user.
     */
    public List<String> getUserRoles(String uid) throws LdapAdminException {
        String cleanUid = requireSafeIdentifier(uid, "uid");
        LdapConfig config = loadConfig();
        ensureUserExists(config, cleanUid);
        List<String> roles = new ArrayList<>(new LinkedHashSet<>(ldapGateway.getRolesByUsername(config, cleanUid)));
        Collections.sort(roles);
        return roles;
    }

    /**
     * Assigns one or more roles to an existing user and returns the updated role list.
     */
    public List<String> addUserRoles(String uid, List<String> roles) throws LdapAdminException {
        String cleanUid = requireSafeIdentifier(uid, "uid");
        List<String> normalizedRoles = normalizeIdentifiers(roles, "role");
        if (normalizedRoles.isEmpty()) {
            throw new IllegalArgumentException("En az bir rol belirtilmelidir.");
        }

        LdapConfig config = loadConfig();
        ensureUserExists(config, cleanUid);
        for (String role : normalizedRoles) {
            if (!ldapGateway.roleExists(config, role)) {
                throw new LdapAdminException("ROLE_NOT_FOUND:" + role);
            }
        }
        ldapGateway.addUserToRoles(config, cleanUid, normalizedRoles);
        LOGGER.info("Added roles {} to LDAP user [{}]", normalizedRoles, cleanUid);
        return getUserRoles(cleanUid);
    }

    /**
     * Removes one or more roles from an existing user and returns the updated role list.
     */
    public List<String> removeUserRoles(String uid, List<String> roles) throws LdapAdminException {
        String cleanUid = requireSafeIdentifier(uid, "uid");
        List<String> normalizedRoles = normalizeIdentifiers(roles, "role");
        if (normalizedRoles.isEmpty()) {
            throw new IllegalArgumentException("En az bir rol belirtilmelidir.");
        }

        LdapConfig config = loadConfig();
        ensureUserExists(config, cleanUid);
        ldapGateway.removeUserFromRoles(config, cleanUid, normalizedRoles);
        LOGGER.info("Removed roles {} from LDAP user [{}]", normalizedRoles, cleanUid);
        return getUserRoles(cleanUid);
    }

    /**
     * Resets an existing LDAP user's password. Generates a strong password if {@code newPassword} is blank.
     *
     * @return {@code true} if a random password was generated, {@code false} if caller supplied one
     */
    public boolean resetUserPassword(String uid, String newPassword) throws LdapAdminException {
        String cleanUid = requireSafeIdentifier(uid, "uid");
        LdapConfig config = loadConfig();
        ensureUserExists(config, cleanUid);

        boolean generated = (newPassword == null || newPassword.isBlank());
        String effectivePassword = generated
                ? generateStrongPassword()
                : newPassword;

        ldapGateway.updatePassword(config, cleanUid, effectivePassword);
        LOGGER.info("Password reset completed for LDAP user [{}] (generated={})", cleanUid, generated);
        return generated;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void ensureUserExists(LdapConfig config, String cleanUid) throws LdapAdminException {
        if (ldapGateway.findUserByUid(config, cleanUid) == null) {
            throw new LdapAdminException("USER_NOT_FOUND");
        }
    }

    private LdapConfig loadConfig() throws LdapAdminException {
        if (mongoDbUtil == null) {
            throw new LdapAdminException("LDAP_CONFIG_UNAVAILABLE");
        }
        Document props = mongoDbUtil.findOne(CONFIG_DB, PROPERTIES_COLLECTION, new Document(FORM_KEY, PRODUCT_KEY));
        if (props == null) {
            throw new LdapAdminException("LDAP_CONFIG_UNAVAILABLE");
        }
        String admin = props.getString(LDAP_ADMIN);
        String password = props.getString(LDAP_WHATISIT);
        String url = props.getString(LDAP_URL_KEY);
        String usersDn = props.getString(LDAP_USERS_DN);
        String rolesDn = props.getString(LDAP_ROLES_DN);

        if (isBlank(admin) || isBlank(password) || isBlank(url) || isBlank(usersDn) || isBlank(rolesDn)) {
            throw new LdapAdminException("LDAP_CONFIG_INCOMPLETE");
        }
        return new LdapConfig(admin, password, url, usersDn, rolesDn);
    }

    static String generateStrongPassword() {
        List<Character> chars = new ArrayList<>(12);
        appendRandom(chars, LOWER, 3);
        appendRandom(chars, UPPER, 3);
        appendRandom(chars, DIGITS, 3);
        appendRandom(chars, SPECIALS, 3);
        Collections.shuffle(chars, SECURE_RANDOM);
        StringBuilder sb = new StringBuilder(chars.size());
        for (char c : chars) {
            sb.append(c);
        }
        return sb.toString();
    }

    private static void appendRandom(List<Character> target, String alphabet, int count) {
        for (int i = 0; i < count; i++) {
            target.add(alphabet.charAt(SECURE_RANDOM.nextInt(alphabet.length())));
        }
    }

    private static String requireSafeIdentifier(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " alanı boş olamaz.");
        }
        String trimmed = value.trim();
        if (!SAFE_IDENTIFIER.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(fieldName + " alanı geçersiz karakterler içeriyor.");
        }
        return trimmed;
    }

    private static List<String> normalizeIdentifiers(List<String> values, String fieldName) {
        if (values == null || values.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String val : values) {
            cleaned.add(requireSafeIdentifier(val, fieldName));
        }
        return new ArrayList<>(cleaned);
    }

    private static Map<String, Object> toUserSummary(MyLdapUser user, List<String> roles, Boolean passwordGenerated) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("uid", user.getUid());
        result.put("email", user.getEmail());
        List<String> sortedRoles = roles != null ? new ArrayList<>(new LinkedHashSet<>(roles)) : new ArrayList<>();
        Collections.sort(sortedRoles);
        result.put("roles", sortedRoles);
        if (passwordGenerated != null) {
            result.put("passwordGenerated", passwordGenerated);
        }
        return result;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // -------------------------------------------------------------------------
    // Configuration & Gateway Abstraction
    // -------------------------------------------------------------------------

    public record LdapConfig(String adminDn, String adminPassword, String url, String usersDn, String rolesDn) {
        public String userDn(String uid) {
            return MessageFormat.format("uid={0}," + usersDn, uid);
        }

        public String groupDn(String role) {
            return MessageFormat.format("cn={0}," + rolesDn, role);
        }
    }

    public interface LdapGateway {
        MyLdapUser findUserByUid(LdapConfig config, String uid) throws LdapAdminException;

        void createUser(LdapConfig config, String uid, String firstName, String lastName, String email, String password)
                throws LdapAdminException;

        List<String> listAllRoles(LdapConfig config) throws LdapAdminException;

        List<String> getRolesByUsername(LdapConfig config, String uid) throws LdapAdminException;

        boolean roleExists(LdapConfig config, String role) throws LdapAdminException;

        void addUserToRoles(LdapConfig config, String uid, List<String> roles) throws LdapAdminException;

        void removeUserFromRoles(LdapConfig config, String uid, List<String> roles) throws LdapAdminException;

        void updatePassword(LdapConfig config, String uid, String newPassword) throws LdapAdminException;
    }

    static class JndiLdapGateway implements LdapGateway {

        private DirContext openContext(LdapConfig config) throws NamingException {
            Hashtable<String, Object> env = new Hashtable<>();
            env.put(Context.SECURITY_PRINCIPAL, config.adminDn());
            env.put(Context.SECURITY_CREDENTIALS, config.adminPassword());
            DirContext initial = new InitialDirContext(env);
            try {
                return (DirContext) initial.lookup(config.url());
            } finally {
                closeQuietly(initial);
            }
        }

        @Override
        public MyLdapUser findUserByUid(LdapConfig config, String uid) throws LdapAdminException {
            DirContext context = null;
            try {
                context = openContext(config);
                Attributes match = new BasicAttributes(true);
                match.put(new BasicAttribute(ATTR_UID, uid));
                NamingEnumeration<SearchResult> answer = context.search(config.usersDn(), match);
                if (answer != null && answer.hasMore()) {
                    SearchResult sr = answer.next();
                    Attribute uidAttr = sr.getAttributes().get(ATTR_UID);
                    Attribute mailAttr = sr.getAttributes().get(ATTR_MAIL);
                    MyLdapUser user = new MyLdapUser();
                    if (uidAttr != null && uidAttr.get() != null) {
                        user.setUid(uidAttr.get().toString());
                    } else {
                        user.setUid(uid);
                    }
                    if (mailAttr != null && mailAttr.get() != null) {
                        user.setEmail(mailAttr.get().toString());
                    }
                    return user;
                }
                return null;
            } catch (NamingException ex) {
                throw new LdapAdminException("LDAP_SEARCH_FAILED", ex);
            } finally {
                closeQuietly(context);
            }
        }

        @Override
        public void createUser(LdapConfig config, String uid, String firstName, String lastName,
                               String email, String password) throws LdapAdminException {
            DirContext context = null;
            try {
                context = openContext(config);
                String fn = firstName == null ? "" : firstName.trim();
                String ln = lastName == null ? "" : lastName.trim();
                String cn = (fn + " " + ln).trim();
                if (cn.isEmpty()) {
                    cn = uid;
                }

                Attributes attributes = new BasicAttributes();
                Attribute objectClasses = new BasicAttribute("objectClass");
                objectClasses.add("person");
                objectClasses.add("organizationalPerson");
                objectClasses.add("inetOrgPerson");
                objectClasses.add("top");

                attributes.put(objectClasses);
                attributes.put(new BasicAttribute(ATTR_UID, uid));
                attributes.put(new BasicAttribute(ATTR_CN, cn));
                attributes.put(new BasicAttribute(ATTR_GIVEN_NAME, fn.isEmpty() ? cn : fn));
                attributes.put(new BasicAttribute(ATTR_SN, ln.isEmpty() ? cn : ln));
                attributes.put(new BasicAttribute(ATTR_MAIL, email));
                attributes.put(new BasicAttribute(ATTR_PASSWORD, password));

                context.createSubcontext(config.userDn(uid), attributes);
            } catch (NamingException ex) {
                throw new LdapAdminException("LDAP_CREATE_USER_FAILED", ex);
            } finally {
                closeQuietly(context);
            }
        }

        @Override
        public List<String> listAllRoles(LdapConfig config) throws LdapAdminException {
            DirContext context = null;
            List<String> roles = new ArrayList<>();
            try {
                context = openContext(config);
                NamingEnumeration<SearchResult> answer = context.search(config.rolesDn(), new BasicAttributes(true));
                while (answer != null && answer.hasMore()) {
                    SearchResult sr = answer.next();
                    Attribute cnAttr = sr.getAttributes().get(ATTR_CN);
                    if (cnAttr != null) {
                        NamingEnumeration<?> values = cnAttr.getAll();
                        while (values.hasMore()) {
                            Object v = values.next();
                            if (v != null) {
                                roles.add(v.toString());
                            }
                        }
                    }
                }
                return roles;
            } catch (NamingException ex) {
                throw new LdapAdminException("LDAP_LIST_ROLES_FAILED", ex);
            } finally {
                closeQuietly(context);
            }
        }

        @Override
        public List<String> getRolesByUsername(LdapConfig config, String uid) throws LdapAdminException {
            DirContext context = null;
            List<String> roles = new ArrayList<>();
            try {
                context = openContext(config);
                String filter = "(&(objectClass=*)(" + ATTR_UNIQUE_MEMBER + "=" + config.userDn(uid) + "))";
                SearchControls controls = new SearchControls();
                controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
                NamingEnumeration<SearchResult> results = context.search(config.rolesDn(), filter, controls);
                while (results != null && results.hasMore()) {
                    SearchResult sr = results.next();
                    Attribute cnAttr = sr.getAttributes().get(ATTR_CN);
                    if (cnAttr != null && cnAttr.get() != null) {
                        roles.add(cnAttr.get().toString());
                    }
                }
                return roles;
            } catch (NamingException ex) {
                throw new LdapAdminException("LDAP_GET_USER_ROLES_FAILED", ex);
            } finally {
                closeQuietly(context);
            }
        }

        @Override
        public boolean roleExists(LdapConfig config, String role) throws LdapAdminException {
            DirContext context = null;
            try {
                context = openContext(config);
                Attributes match = new BasicAttributes(true);
                match.put(new BasicAttribute(ATTR_CN, role));
                NamingEnumeration<SearchResult> results = context.search(config.rolesDn(), match);
                return results != null && results.hasMoreElements();
            } catch (NamingException ex) {
                return false;
            } finally {
                closeQuietly(context);
            }
        }

        @Override
        public void addUserToRoles(LdapConfig config, String uid, List<String> roles) throws LdapAdminException {
            modifyRoleMembership(config, uid, roles, DirContext.ADD_ATTRIBUTE);
        }

        @Override
        public void removeUserFromRoles(LdapConfig config, String uid, List<String> roles) throws LdapAdminException {
            modifyRoleMembership(config, uid, roles, DirContext.REMOVE_ATTRIBUTE);
        }

        private void modifyRoleMembership(LdapConfig config, String uid, List<String> roles, int modOp)
                throws LdapAdminException {
            DirContext context = null;
            try {
                context = openContext(config);
                String userDn = config.userDn(uid);
                for (String role : roles) {
                    ModificationItem[] mods = new ModificationItem[]{
                        new ModificationItem(modOp, new BasicAttribute(ATTR_UNIQUE_MEMBER, userDn))
                    };
                    context.modifyAttributes(config.groupDn(role), mods);
                }
            } catch (NamingException ex) {
                throw new LdapAdminException("LDAP_MODIFY_ROLE_FAILED", ex);
            } finally {
                closeQuietly(context);
            }
        }

        @Override
        public void updatePassword(LdapConfig config, String uid, String newPassword) throws LdapAdminException {
            DirContext context = null;
            try {
                context = openContext(config);
                BasicAttributes attrs = new BasicAttributes();
                attrs.put(new BasicAttribute(ATTR_PASSWORD, newPassword));
                context.modifyAttributes(config.userDn(uid), DirContext.REPLACE_ATTRIBUTE, attrs);
            } catch (NamingException ex) {
                throw new LdapAdminException("LDAP_UPDATE_PASSWORD_FAILED", ex);
            } finally {
                closeQuietly(context);
            }
        }

        private void closeQuietly(DirContext context) {
            if (context != null) {
                try {
                    context.close();
                } catch (NamingException ex) {
                    LOGGER.debug("Ignoring error while closing DirContext", ex);
                }
            }
        }
    }
}
