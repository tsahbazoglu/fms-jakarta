package tr.org.tspb.web.service;

import static tr.org.tspb.constants.ProjectConstants.*;

import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.common.services.AppScopeSrvCtrl;
import tr.org.tspb.constants.ProjectConstants;
import tr.org.tspb.constants.exceptions.FormConfigException;
import tr.org.tspb.constants.exceptions.NullNotExpectedException;
import tr.org.tspb.datamodel.dao.FmsForm;
import tr.org.tspb.datamodel.dao.MyProject;
import tr.org.tspb.datamodel.gui.FormDef;
import tr.org.tspb.datamodel.gui.FormItem;
import tr.org.tspb.datamodel.gui.ModuleItem;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;
import tr.org.tspb.web.api.ApiException;
import tr.org.tspb.web.api.v1.dto.NavigationFormDto;
import tr.org.tspb.web.api.v1.dto.NavigationModuleDto;

/**
 * Headless, stateless service that builds the role-filtered navigation tree
 * (modules and forms) from {@code CONFIG_DB}.
 * <p>
 * Shared by both {@code NavigationResource} (REST API) and {@code MainFrame} (JSF bridge).
 */
@ApplicationScoped
public class NavigationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(NavigationService.class);
    private static final long NAV_CACHE_TTL_MS = 60_000L;

    private record CachedNavTree(List<NavigationModuleDto> modules, long expiresAtMs) {}

    private final Map<String, CachedNavTree> navTreeCache = new ConcurrentHashMap<>();

    public void clearCache() {
        navTreeCache.clear();
    }

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    @Inject
    private AppScopeSrvCtrl appScopeSrvCtrl;

    public NavigationService() {
    }

    /** Package-private constructor for unit testing. */
    NavigationService(MongoDbUtilIntr mongoDbUtil, AppScopeSrvCtrl appScopeSrvCtrl) {
        this.mongoDbUtil = mongoDbUtil;
        this.appScopeSrvCtrl = appScopeSrvCtrl;
    }

    /**
     * Loads sorted {@link ModuleItem}s with populated {@link FormDef} lists
     * accessible to the given user roles.
     */
    public List<ModuleItem> loadModuleItems(Collection<String> roles)
            throws NullNotExpectedException, FormConfigException {
        return loadModuleItemsInternal(roles, null, null);
    }

    private List<ModuleItem> loadModuleItemsInternal(
            Collection<String> roles,
            Map<String, Integer> dimByFormKey,
            Map<String, String> typeByFormKey)
            throws NullNotExpectedException, FormConfigException {
        Set<String> roleSet = normalizeRoles(roles);
        if (roleSet.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> roleList = new ArrayList<>(roleSet);

        Bson moduleFilter = Filters.and(
                Filters.elemMatch(ACCESS_CONTROL, Filters.eq(DOLAR_IN, roleList)),
                Filters.eq(TYPE, NODE),
                Filters.eq(ENABLED, true));

        List<Document> projectsCursor = mongoDbUtil.find(CONFIG_DB, CFG_TABLE_PROJECT);
        List<ModuleItem> moduleList = new ArrayList<>();

        if (projectsCursor != null) {
            for (Document project : projectsCursor) {
                MyProject myProject = resolveProject(project);
                if (myProject == null) {
                    continue;
                }
                List<Document> listOfModules = mongoDbUtil.find(CONFIG_DB, myProject.getConfigTable(), moduleFilter);
                if (listOfModules != null) {
                    for (Document moduleDoc : listOfModules) {
                        moduleList.add(new ModuleItem(moduleDoc, myProject));
                    }
                }
            }
        }

        moduleList.sort(Comparator.comparingInt(ModuleItem::getMenuOrder));

        boolean isArchitect = roleSet.contains(ProjectConstants.ARCHITECT_ROLE);
        for (ModuleItem moduleItem : moduleList) {
            List<FormDef> forms = loadModuleForms(moduleItem, roleSet, roleList, isArchitect, dimByFormKey, typeByFormKey);
            moduleItem.createList(forms);
        }

        return moduleList;
    }

    /**
     * Returns the role-filtered navigation tree as API DTOs (cached per role-set for 60s).
     */
    public List<NavigationModuleDto> getNavigationTree(Collection<String> roles) {
        try {
            Set<String> roleSet = normalizeRoles(roles);
            if (roleSet.isEmpty()) {
                return Collections.emptyList();
            }
            String cacheKey = String.join(",", new TreeSet<>(roleSet));
            long now = System.currentTimeMillis();
            CachedNavTree cached = navTreeCache.get(cacheKey);
            if (cached != null && cached.expiresAtMs() > now) {
                return cached.modules();
            }

            Map<String, Integer> dimByFormKey = new HashMap<>();
            Map<String, String> typeByFormKey = new HashMap<>();
            List<ModuleItem> items = loadModuleItemsInternal(roleSet, dimByFormKey, typeByFormKey);
            List<NavigationModuleDto> result = new ArrayList<>(items.size());
            for (ModuleItem item : items) {
                result.add(toModuleDto(item, dimByFormKey, typeByFormKey));
            }
            List<NavigationModuleDto> immutable = Collections.unmodifiableList(result);
            navTreeCache.put(cacheKey, new CachedNavTree(immutable, now + NAV_CACHE_TTL_MS));
            return immutable;
        } catch (FormConfigException | NullNotExpectedException ex) {
            LOGGER.error("Configuration error while loading navigation tree", ex);
            throw ApiException.internalError(
                    "navigation_config_error",
                    "Menü bilgileri yüklenirken bir yapılandırma hatası oluştu.",
                    ex);
        } catch (Exception ex) {
            LOGGER.error("Unexpected error while loading navigation tree", ex);
            throw ApiException.internalError(
                    "navigation_load_failed",
                    "Menü bilgileri yüklenirken bir hata oluştu.",
                    ex);
        }
    }

    /**
     * Returns a single authorized navigation module by {@code moduleKey}.
     */
    public NavigationModuleDto getModule(String moduleKey, Collection<String> roles) {
        if (moduleKey == null || moduleKey.isBlank()) {
            throw ApiException.badRequest("missing_module_key", "Modül anahtarı zorunludur.");
        }
        return getNavigationTree(roles).stream()
                .filter(m -> moduleKey.equals(m.getModuleKey()))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("module_not_found", "Modül bulunamadı."));
    }

    private List<FormDef> loadModuleForms(
            ModuleItem moduleItem,
            Set<String> roleSet,
            List<String> roleList,
            boolean isArchitect,
            Map<String, Integer> dimByFormKey,
            Map<String, String> typeByFormKey) {
        String configTable = moduleItem.getProject().getConfigTable();
        List<FormItem> formItems = new ArrayList<>();

        // Legacy upperNodes.<moduleKey> schema
        Document legacyQuery = new Document()
                .append(UPPER_NODES.concat(DOT).concat(moduleItem.getModuleKey()), new Document(DOLAR_EXISTS, true))
                .append(ACCESS_CONTROL, new Document(DOLAR_IN, roleList));
        collectEnabledForms(mongoDbUtil.find(CONFIG_DB, configTable, legacyQuery), roleSet, formItems, dimByFormKey, typeByFormKey);

        // Schema v1.10 / v1.11 upperNodes array/value schema
        Bson v110Filter = Filters.and(
                Filters.or(
                        Filters.eq(FmsForm.SCHEMA_VERSION, FmsForm.SCHEMA_VERSION_110),
                        Filters.eq(FmsForm.SCHEMA_VERSION, FmsForm.SCHEMA_VERSION_111)),
                Filters.eq(UPPER_NODES, moduleItem.getModuleKey()),
                Filters.eq(ACCESS_CONTROL, new Document(DOLAR_IN, roleList)));
        collectEnabledForms(mongoDbUtil.find(CONFIG_DB, configTable, v110Filter), roleSet, formItems, dimByFormKey, typeByFormKey);

        formItems.sort(Comparator.comparingInt(FormItem::getMenuOrder));

        List<FormDef> formDefs = new ArrayList<>(formItems.size());
        for (FormItem formItem : formItems) {
            String info = formItem.getKey().concat(COMMA).concat(moduleItem.getProjectKey());
            String formCode = isArchitect ? formItem.getForm() : null;
            formDefs.add(new FormDef(info, formItem.getRawName(), formCode));
        }
        return formDefs;
    }

    private void collectEnabledForms(
            List<Document> docs,
            Set<String> roleSet,
            List<FormItem> target,
            Map<String, Integer> dimByFormKey,
            Map<String, String> typeByFormKey) {
        if (docs == null) {
            return;
        }
        for (Document doc : docs) {
            Object formDisabled = doc.get(DISABLED);
            if (Boolean.TRUE.equals(formDisabled)) {
                continue;
            }
            if (formDisabled instanceof Document disabledDoc) {
                String notOnRole = disabledDoc.getString(NOT_ON_USER_ROLE);
                if (notOnRole == null || !roleSet.contains(notOnRole)) {
                    continue;
                }
            }
            String fk = doc.getString(FORM_KEY);
            if (fk != null) {
                if (dimByFormKey != null) {
                    Integer resolvedDim = FormMetadataService.resolveDimension(doc, roleSet);
                    if (resolvedDim != null) {
                        dimByFormKey.put(fk, resolvedDim);
                    }
                }
                if (typeByFormKey != null && doc.get("formType") != null) {
                    typeByFormKey.put(fk, doc.get("formType").toString());
                }
            }
            target.add(new FormItem(doc));
        }
    }

    private MyProject resolveProject(Document projectDoc) throws NullNotExpectedException, FormConfigException {
        if (appScopeSrvCtrl != null) {
            return appScopeSrvCtrl.getProject(projectDoc.getString(FORM_KEY), projectDoc);
        }
        return new MyProject(projectDoc, null, null, null, null);
    }

    private NavigationModuleDto toModuleDto(
            ModuleItem item,
            Map<String, Integer> dimByFormKey,
            Map<String, String> typeByFormKey) {
        List<NavigationFormDto> forms = new ArrayList<>();
        if (item.getMyLinks() != null) {
            for (FormDef def : item.getMyLinks()) {
                String value = def.getValue();
                String formKey = value != null && value.contains(COMMA)
                        ? value.substring(0, value.indexOf(COMMA))
                        : value;
                forms.add(new NavigationFormDto(
                        formKey,
                        item.getProjectKey(),
                        value,
                        def.getLabel(),
                        def.getRawLabel(),
                        def.getFormCode(),
                        dimByFormKey.get(formKey),
                        typeByFormKey.get(formKey)));
            }
        }
        return new NavigationModuleDto(
                item.getModuleKey(),
                item.getProjectKey(),
                item.getName(),
                item.getRawName(),
                item.getMenuOrder(),
                forms);
    }

    private Set<String> normalizeRoles(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> set = new LinkedHashSet<>();
        for (String role : roles) {
            if (role != null && !role.isBlank()) {
                set.add(role);
            }
        }
        return set;
    }
}
