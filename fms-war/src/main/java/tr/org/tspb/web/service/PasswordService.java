package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import jakarta.annotation.Resource;
import jakarta.enterprise.context.ApplicationScoped;
import java.text.MessageFormat;
import java.util.Hashtable;
import java.util.Properties;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.web.api.ApiException;

/**
 * Headless, JSF-free service for updating a user's LDAP password.
 * Shared by both {@code PasswordResource} (REST API) and {@code UpdatePassword} (JSF bridge).
 */
@ApplicationScoped
public class PasswordService {

    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordService.class);

    public static final String USERS_OU = "ou=Users,dc=example,dc=com";

    @Resource(lookup = "fms/environment")
    private String environment;

    @Resource(name = "fms/productProperties")
    private Properties productProperties;

    @Resource(name = "fms/testProperties")
    private Properties testProperties;

    public static String createUserDN(String username) {
        return MessageFormat.format("uid={0}," + USERS_OU, username);
    }

    public Properties getServerProperties() {
        if (environment == null) {
            return null;
        }
        return switch (environment) {
            case PRODUCT -> productProperties;
            case TEST -> testProperties;
            default -> null;
        };
    }

    /**
     * Updates the LDAP {@code userPassword} attribute for the given user.
     *
     * @param username    authenticated user's login name
     * @param newPassword new password value
     * @throws ApiException on validation failure or LDAP communication error
     */
    public void updatePassword(String username, String newPassword) {
        if (username == null || username.isBlank()) {
            throw ApiException.unauthorized("Kimlik doğrulama gerekli.");
        }
        if (newPassword == null || newPassword.isBlank()) {
            throw ApiException.badRequest("invalid_password", "Yeni şifre boş olamaz.");
        }

        Properties serverProps = getServerProperties();
        if (serverProps == null) {
            LOGGER.error("Server properties could not be resolved for environment [{}]", environment);
            throw ApiException.internalError(
                    "ldap_config_error",
                    "Şifre güncelleme işlemi sırasında bir hata oluştu.",
                    null);
        }

        String userDN = createUserDN(username);
        String ldapAdmin = serverProps.getProperty(LDAP_ADMIN);
        String ldapPswd = serverProps.getProperty(LDAP_WHATISIT);
        String ldapUrl = serverProps.getProperty(LDAP_URL);

        Hashtable<String, Object> env = new Hashtable<>();
        env.put(Context.SECURITY_PRINCIPAL, ldapAdmin);
        env.put(Context.SECURITY_CREDENTIALS, ldapPswd);

        DirContext initial = null;
        DirContext context = null;
        try {
            initial = new InitialDirContext(env);
            context = (DirContext) initial.lookup(ldapUrl);

            BasicAttributes attributes = new BasicAttributes();
            attributes.put(new BasicAttribute("userPassword", newPassword));

            context.modifyAttributes(userDN, DirContext.REPLACE_ATTRIBUTE, attributes);
            LOGGER.info("LDAP password updated successfully for user [{}]", username);
        } catch (NamingException ex) {
            LOGGER.error("Failed to update LDAP password for user [{}]", username, ex);
            throw ApiException.internalError(
                    "password_update_failed",
                    "Şifre güncelleme işlemi sırasında bir hata oluştu.",
                    ex);
        } finally {
            closeQuietly(context);
            closeQuietly(initial);
        }
    }

    private void closeQuietly(DirContext ctx) {
        if (ctx != null) {
            try {
                ctx.close();
            } catch (NamingException ex) {
                LOGGER.debug("Ignoring error while closing LDAP DirContext", ex);
            }
        }
    }
}
