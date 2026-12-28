package tr.org.tspb.web.api.v1.dto;

import java.util.List;

/**
 * Request payload for assigning LDAP roles via {@code POST /api/v1/admin/users/{uid}/roles}.
 */
public class LdapRolesRequest {

    private List<String> roles;

    public List<String> getRoles() {
        return roles;
    }

    public void setRoles(List<String> roles) {
        this.roles = roles;
    }
}
