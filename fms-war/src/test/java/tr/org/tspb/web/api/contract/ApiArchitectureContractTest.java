package tr.org.tspb.web.api.contract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.RequestScoped;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.Test;
import tr.org.tspb.common.services.UserProfileService;
import tr.org.tspb.service.AttachmentService;
import tr.org.tspb.service.BulkCopyService;
import tr.org.tspb.service.BulkUploadService;
import tr.org.tspb.service.EmailNotificationService;
import tr.org.tspb.service.FieldLookupService;
import tr.org.tspb.service.MasakRiskService;
import tr.org.tspb.service.OneDimPageService;
import tr.org.tspb.service.PivotDataService;
import tr.org.tspb.service.PivotEngineService;
import tr.org.tspb.service.RecordVersionService;
import tr.org.tspb.service.TableModifyService;
import tr.org.tspb.service.TableQueryService;
import tr.org.tspb.service.WorkflowService;
import tr.org.tspb.util.tools.ApiPathPrinter;
import tr.org.tspb.web.service.BrandingService;
import tr.org.tspb.web.service.CountryService;
import tr.org.tspb.web.service.ExportFileService;
import tr.org.tspb.web.service.FormDataService;
import tr.org.tspb.web.service.FormMetadataService;
import tr.org.tspb.web.service.FormSchemaValidationService;
import tr.org.tspb.web.service.FreeDesignService;
import tr.org.tspb.web.service.I18nService;
import tr.org.tspb.web.service.NavigationService;
import tr.org.tspb.web.service.OpenApiService;
import tr.org.tspb.web.service.PivotMatrixService;
import tr.org.tspb.web.service.SurveyService;
import tr.org.tspb.web.service.TuikImportService;
import tr.org.tspb.web.service.UserPreferencesService;

/**
 * Phase 2 architectural contract tests verifying every registered {@code /api/v1/*}
 * endpoint and extracted headless service.
 */
public class ApiArchitectureContractTest {

    private static final List<Class<?>> EXTRACTED_HEADLESS_SERVICES = Arrays.asList(
            BrandingService.class,
            CountryService.class,
            ExportFileService.class,
            FormDataService.class,
            FormMetadataService.class,
            FormSchemaValidationService.class,
            FreeDesignService.class,
            I18nService.class,
            NavigationService.class,
            OpenApiService.class,
            PivotMatrixService.class,
            SurveyService.class,
            TuikImportService.class,
            UserPreferencesService.class,
            AttachmentService.class,
            BulkCopyService.class,
            BulkUploadService.class,
            EmailNotificationService.class,
            FieldLookupService.class,
            MasakRiskService.class,
            OneDimPageService.class,
            PivotDataService.class,
            PivotEngineService.class,
            RecordVersionService.class,
            TableModifyService.class,
            TableQueryService.class,
            UserProfileService.class,
            WorkflowService.class
    );

    private static final List<String> MANAGED_BEAN_SOURCE_PATHS = Arrays.asList(
            "table/src/main/java/tr/org/tspb/table/AbstractViewer.java",
            "table/src/main/java/tr/org/tspb/table/FmsTableView.java",
            "table/src/main/java/tr/org/tspb/table/FmsTable.java",
            "table/src/main/java/tr/org/tspb/table/TwoDimModifyCtrl.java",
            "table/src/main/java/tr/org/tspb/table/TwoDimViewCtrl.java",
            "table/src/main/java/tr/org/tspb/table/FmsBulkUpload.java",
            "table/src/main/java/tr/org/tspb/table/FmsMultiFormBulkUpload.java",
            "table/src/main/java/tr/org/tspb/table/MasakMB.java",
            "table/src/main/java/tr/org/tspb/table/BulkCopyBean.java",
            "table/src/main/java/tr/org/tspb/table/EmailMB.java",
            "page/src/main/java/tr/org/tspb/page/CrudOneDim.java",
            "pivot/src/main/java/tr/org/tspb/pivot/ctrl/PivotImpl.java",
            "pivot/src/main/java/tr/org/tspb/pivot/ctrl/PivotModifierCtrl.java",
            "pivot/src/main/java/tr/org/tspb/pivot/ctrl/PivotViewerCtrl.java",
            "pivot/src/main/java/tr/org/tspb/pivot/ctrl/PivotResave.java",
            "pivot/src/main/java/tr/org/tspb/pivot/simple/ctrl/SimplePivotCtrlAdmin.java",
            "pivot/src/main/java/tr/org/tspb/pivot/simple/ctrl/SimplePivotCtrl.java",
            "workflow/src/main/java/tr/org/tspb/workflow/WorkFlowCtrl.java",
            "common/src/main/java/tr/org/tspb/common/services/LoginController.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/MainFrame.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/FreeDesigner.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/TemplateThemeHandler.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/CrudFourDim.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/ImporController.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/FmsLabels.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/UpdateAjaxMB.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/GridBean.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/CountryRegistry.java",
            "fms-war/src/main/java/tr/org/tspb/web/session/mb/HandsontableMB.java"
    );

    @Test
    public void allRegisteredEndpoints_followV1ConventionAndHaveNoDuplicates() {
        assertEquals("/api", ApiPathPrinter.detectApplicationPath());

        List<ApiPathPrinter.EndpointInfo> endpoints = ApiPathPrinter.scanEndpoints("/");
        assertTrue("Expected at least 67 endpoints, found " + endpoints.size(), endpoints.size() >= 67);

        Set<String> seen = new HashSet<>();
        for (ApiPathPrinter.EndpointInfo ep : endpoints) {
            assertTrue("Endpoint must be under /api/: " + ep.getFullUri(),
                    ep.getFullUri().startsWith("/api/"));
            String key = ep.getHttpMethod() + " " + ep.getFullUri();
            assertTrue("Duplicate endpoint registration: " + key, seen.add(key));
        }

        Set<String> uris = endpoints.stream()
                .map(ApiPathPrinter.EndpointInfo::getFullUri)
                .collect(Collectors.toSet());

        List<String> requiredCorePaths = Arrays.asList(
                "/api/v1/health",
                "/api/v1/me",
                "/api/v1/catalog",
                "/api/v1/openapi.json",
                "/api/v1/branding",
                "/api/v1/countries",
                "/api/v1/i18n/labels",
                "/api/v1/i18n/locales",
                "/api/v1/preferences",
                "/api/v1/navigation/modules",
                "/api/v1/schemas",
                "/api/v1/exports",
                "/api/v1/surveys/{surveyKey}",
                "/api/v1/forms/{projectKey}/{formKey}",
                "/api/v1/forms/{projectKey}/{formKey}/records",
                "/api/v1/forms/{projectKey}/{formKey}/pivot/query",
                "/api/v1/forms/{projectKey}/{formKey}/pivot/cells",
                "/api/v1/forms/{projectKey}/{formKey}/records/{id}/attachments",
                "/api/v1/forms/{projectKey}/{formKey}/records/{id}/versions",
                "/api/v1/forms/{projectKey}/{formKey}/records/{id}/workflow/history",
                "/api/v1/forms/{projectKey}/{formKey}/records/{id}/workflow/transition",
                "/api/v1/forms/{projectKey}/{formKey}/fields/{fieldKey}/options",
                "/api/v1/forms/{projectKey}/{formKey}/bulk-copy",
                "/api/v1/forms/{projectKey}/{formKey}/bulk-upload/xlsx",
                "/api/v1/forms/{projectKey}/{formKey}/emails/preview",
                "/api/v1/free-forms/{projectKey}/{formKey}/records",
                "/api/v1/masak/catalog",
                "/api/v1/masak/risks",
                "/api/v1/imports/imim-tuik/xlsx"
        );
        for (String required : requiredCorePaths) {
            assertTrue("Missing required core API path: " + required, uris.contains(required));
        }
    }

    @Test
    public void allV1Resources_areRequestScopedAndJsfFree() throws Exception {
        List<ApiPathPrinter.EndpointInfo> endpoints = ApiPathPrinter.scanEndpoints("/");
        Set<String> resourceSimpleNames = endpoints.stream()
                .filter(ep -> ep.getFullUri().startsWith("/api/v1/"))
                .map(ep -> ep.getHandler().split("#")[0])
                .collect(Collectors.toSet());

        assertFalse("Expected discovered v1 resources", resourceSimpleNames.isEmpty());

        for (String simpleName : resourceSimpleNames) {
            Class<?> clazz = Class.forName("tr.org.tspb.web.api.v1." + simpleName);
            assertNotNull(simpleName + " must be @RequestScoped",
                    clazz.getAnnotation(RequestScoped.class));
            assertJsfFree(clazz);
            for (Field field : clazz.getDeclaredFields()) {
                String typeName = field.getType().getName();
                assertFalse(simpleName + " must not inject direct MongoDB client/util: " + typeName,
                        typeName.contains("MongoDbUtil") || typeName.contains("MongoClient"));
            }
        }
    }

    @Test
    public void allExtractedServices_areApplicationScopedAndJsfFree() {
        for (Class<?> serviceClass : EXTRACTED_HEADLESS_SERVICES) {
            assertNotNull(serviceClass.getSimpleName() + " must be @ApplicationScoped",
                    serviceClass.getAnnotation(ApplicationScoped.class));
            assertJsfFree(serviceClass);
        }
    }

    @Test
    public void allJsfManagedBeans_haveNoDirectMongoDbInjectionAndPublicMethodsOnly() throws Exception {
        Path repoRoot = Path.of("").toAbsolutePath();
        if (!Files.exists(repoRoot.resolve("fms-war"))) {
            repoRoot = repoRoot.getParent();
        }
        Pattern privateMethodPattern = Pattern.compile("^\\s*(private|protected)\\s+[\\w<>\\[\\], ?]+\\s+\\w+\\s*\\(", Pattern.MULTILINE);
        Pattern directMongoPattern = Pattern.compile("\\bmongoDbUtil\\b|\\bMongoClient\\b|\\bFilters\\.|\\bAggregates\\.");

        for (String relPath : MANAGED_BEAN_SOURCE_PATHS) {
            Path file = repoRoot.resolve(relPath);
            assertTrue("Expected managed bean source file: " + file, Files.exists(file));
            String source = Files.readString(file, StandardCharsets.UTF_8);

            Matcher mongoMatcher = directMongoPattern.matcher(source);
            assertFalse(relPath + " must not contain direct MongoDB calls (found: "
                    + (mongoMatcher.find() ? mongoMatcher.group() : "") + ")",
                    directMongoPattern.matcher(source).find());

            Matcher privMatcher = privateMethodPattern.matcher(source);
            assertFalse(relPath + " must expose only public methods (found: "
                    + (privMatcher.find() ? privMatcher.group().trim() : "") + ")",
                    privateMethodPattern.matcher(source).find());
        }
    }

    private static void assertJsfFree(Class<?> clazz) {
        for (Field field : clazz.getDeclaredFields()) {
            String typeName = field.getType().getName();
            assertFalse(clazz.getSimpleName() + " must not reference JSF type in field: " + typeName,
                    typeName.startsWith("jakarta.faces.") || typeName.startsWith("javax.faces."));
        }
        for (Method method : clazz.getDeclaredMethods()) {
            String retName = method.getReturnType().getName();
            assertFalse(clazz.getSimpleName() + " must not return JSF type: " + retName,
                    retName.startsWith("jakarta.faces.") || retName.startsWith("javax.faces."));
            for (Class<?> paramType : method.getParameterTypes()) {
                String pName = paramType.getName();
                assertFalse(clazz.getSimpleName() + " must not accept JSF type: " + pName,
                        pName.startsWith("jakarta.faces.") || pName.startsWith("javax.faces."));
            }
        }
    }
}
