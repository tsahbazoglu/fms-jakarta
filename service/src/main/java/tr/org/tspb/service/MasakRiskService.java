package tr.org.tspb.service;

import static tr.org.tspb.constants.ProjectConstants.MONGO_ID;
import static tr.org.tspb.constants.ProjectConstants.MONGO_LDAP_UID;

import com.mongodb.client.model.Filters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Collections;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tr.org.tspb.util.qualifier.KeepOpenQualifier;
import tr.org.tspb.util.tools.MongoDbUtilIntr;

/**
 * Headless, stateless service managing the MASAK risk & measure catalog
 * and per-member submissions in {@code anketdb.masakRisk}.
 * <p>
 * Shared by both {@code MasakMB} (JSF bridge in {@code table}) and
 * {@code MasakResource} (REST API in {@code fms-war}).
 */
@ApplicationScoped
public class MasakRiskService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MasakRiskService.class);

    public static final String MASAK_DB = "anketdb";
    public static final String MASAK_COLLECTION = "masakRisk";
    public static final String FIELD_MEMBER_ID = "memberId";
    public static final String FIELD_RISK_CODE = "risk-code";
    public static final int TOTAL_REQUIRED_RISKS = 27;

    @Inject
    @KeepOpenQualifier
    private MongoDbUtilIntr mongoDbUtil;

    private final List<RiskCatalogItem> riskCatalog;
    private final List<MeasureCatalogItem> measureCatalog;

    public MasakRiskService() {
        this.riskCatalog = buildRiskCatalog();
        this.measureCatalog = buildMeasureCatalog();
    }

    /** Constructor for unit testing. */
    public MasakRiskService(MongoDbUtilIntr mongoDbUtil) {
        this();
        this.mongoDbUtil = mongoDbUtil;
    }

    public static class RiskCatalogItem {
        private final String code;
        private final String description;
        private final boolean categoryHeader;

        public RiskCatalogItem(String code, String description, boolean categoryHeader) {
            this.code = code;
            this.description = description;
            this.categoryHeader = categoryHeader;
        }

        public String getCode() {
            return code;
        }

        public String getDescription() {
            return description;
        }

        public boolean isCategoryHeader() {
            return categoryHeader;
        }
    }

    public static class MeasureCatalogItem {
        private final String code;
        private final String description;

        public MeasureCatalogItem(String code, String description) {
            this.code = code;
            this.description = description;
        }

        public String getCode() {
            return code;
        }

        public String getDescription() {
            return description;
        }
    }

    public static class SaveRiskResult {
        private final long submittedCount;
        private final int totalRequired;
        private final boolean completed;
        private final boolean exceeded;
        private final String message;

        public SaveRiskResult(long submittedCount, int totalRequired, boolean completed, boolean exceeded, String message) {
            this.submittedCount = submittedCount;
            this.totalRequired = totalRequired;
            this.completed = completed;
            this.exceeded = exceeded;
            this.message = message;
        }

        public long getSubmittedCount() {
            return submittedCount;
        }

        public int getTotalRequired() {
            return totalRequired;
        }

        public boolean isCompleted() {
            return completed;
        }

        public boolean isExceeded() {
            return exceeded;
        }

        public String getMessage() {
            return message;
        }
    }

    public List<RiskCatalogItem> getRiskCatalog() {
        return riskCatalog;
    }

    public List<MeasureCatalogItem> getMeasureCatalog() {
        return measureCatalog;
    }

    public boolean isValidRiskCode(String riskCode) {
        if (riskCode == null || riskCode.isBlank()) {
            return false;
        }
        return riskCatalog.stream().anyMatch(r -> !r.isCategoryHeader() && r.getCode().equals(riskCode));
    }

    public ObjectId resolveMemberObjectId(String username) {
        if (username == null || username.isBlank() || mongoDbUtil == null) {
            return null;
        }
        Document memberDoc = mongoDbUtil.findOne("uysdb", "common", new Document(MONGO_LDAP_UID, username));
        return memberDoc != null ? memberDoc.getObjectId(MONGO_ID) : null;
    }

    public List<Document> findSubmittedRisks(ObjectId memberId) {
        if (memberId == null) {
            return Collections.emptyList();
        }
        List<Document> docs = mongoDbUtil.find(MASAK_DB, MASAK_COLLECTION, Filters.eq(FIELD_MEMBER_ID, memberId));
        return docs != null ? docs : Collections.emptyList();
    }

    public Document findRiskDetail(ObjectId memberId, String riskCode) {
        if (memberId == null || riskCode == null || riskCode.isBlank()) {
            return null;
        }
        return mongoDbUtil.findOne(MASAK_DB, MASAK_COLLECTION,
                Filters.and(
                        Filters.eq(FIELD_MEMBER_ID, memberId),
                        Filters.eq(FIELD_RISK_CODE, riskCode)));
    }

    public SaveRiskResult saveRisk(ObjectId memberId, Document riskDoc) {
        if (memberId == null || riskDoc == null) {
            throw new IllegalArgumentException("Member ID and risk document are required");
        }
        Document toSave = new Document(riskDoc);
        toSave.append(FIELD_MEMBER_ID, memberId);

        ObjectId recordId = toSave.get(MONGO_ID, ObjectId.class);
        if (recordId != null) {
            mongoDbUtil.updateOne(MASAK_DB, MASAK_COLLECTION, Filters.eq(MONGO_ID, recordId), toSave);
        } else {
            mongoDbUtil.upsertOne(
                    MASAK_DB,
                    MASAK_COLLECTION,
                    Filters.and(
                            Filters.eq(FIELD_MEMBER_ID, memberId),
                            Filters.eq(FIELD_RISK_CODE, toSave.getString(FIELD_RISK_CODE))),
                    toSave);
        }

        long count = mongoDbUtil.count(MASAK_DB, MASAK_COLLECTION, Filters.eq(FIELD_MEMBER_ID, memberId));

        if (count < TOTAL_REQUIRED_RISKS) {
            String msg = String.format("%d risk faktöründen %d risk faktörü iletildi. Anket Tamamlanmadı.",
                    TOTAL_REQUIRED_RISKS, count);
            return new SaveRiskResult(count, TOTAL_REQUIRED_RISKS, false, false, msg);
        }
        if (count == TOTAL_REQUIRED_RISKS) {
            String msg = String.format("%d risk faktöründen %d risk faktörü iletildi. Anket Tamamlandı.",
                    TOTAL_REQUIRED_RISKS, count);
            return new SaveRiskResult(count, TOTAL_REQUIRED_RISKS, true, false, msg);
        }

        LOGGER.error("Masak risk count exceeded limit: memberId={}, count={}, limit={}",
                memberId, count, TOTAL_REQUIRED_RISKS);
        return new SaveRiskResult(count, TOTAL_REQUIRED_RISKS, false, true, "Hata Oluştu");
    }

    private static List<RiskCatalogItem> buildRiskCatalog() {
        return List.of(
                new RiskCatalogItem("1", "Müşteri Profiline İlişkin Risk Faktörleri", true),
                new RiskCatalogItem("1.1", "Yerli ve Yabancı Siyasi Nüfuz Sahibi kişiler (eşleri, birinci derece akrabaları veya yakınları dahil) ve/veya bu kişiler ile ilişkili kişiler ile iş ilişkisine girilmesi", false),
                new RiskCatalogItem("1.2", "Tüzel kişilerin ortaklarına ve/veya gerçek faydalanıcılarına ilişkin bilgi ve belgelerin kurumlar ile paylaşılmaması ve/veya gerçek faydalanıcının tespitinin zorluğu", false),
                new RiskCatalogItem("1.3", "Walk-in müşteri (Tanınmayan müşteri) oranlarının yüksek olması", false),
                new RiskCatalogItem("1.4", "Yasaklı kurum ve kişilerle (hakkında MVD kararı olanlar, işlem yasağı olanlar gibi) iş ilişkisine girilmesi", false),
                new RiskCatalogItem("1.5", "SGA/TF ile mücadele konusunda yeterli bilgi sahibi olmadığı değerlendirilen ve/veya küçük sermaye yapısına sahip kurumlarla iş ilişkisine girilmesi", false),
                new RiskCatalogItem("1.6", "Talep edilen işlemin nihai faydalanıcısının tespit edilememesi", false),
                new RiskCatalogItem("1.7", "Yeni faaliyete geçen tüzel kişi müşterilerin kısa süre içerisinde kendi ana faaliyetleri kapsamında yüksek kar göstermesi", false),
                new RiskCatalogItem("1.8", "Müşterinin mali profili ile uyumsuz işlem gerçekleştirmesi (mesleği ve faaliyetleri, gelir kaynakları ve gelir düzeyi ile ilgisi kurulamayan)", false),
                new RiskCatalogItem("1.9", "Yüksek riskli sektörlerde işlem yapan müşteriler (denizcilik, nakliye, inşaat, benzin istasyonu gibi)", false),
                new RiskCatalogItem("1.10", "Hakkında olumsuz medya haberleri çıkan müşteriler ile iş ilişkisine girilmesi (örneğin haklarında devam eden veya sonuçlanmış dava haberleri)", false),
                new RiskCatalogItem("1.11", "İzinsiz veya vekaletname olmaksızın portföy yöneticiliği yapılması (müşterinin çok sayıda hesabın sahibi, ortağı, vekili olması)", false),
                new RiskCatalogItem("2", "Ürüne/Hizmete İlişkin Risk Faktörleri", true),
                new RiskCatalogItem("2.1", "Ürün yapısının/işlemlerinin çok aşamalı ve/veya karışık olması, şeffaf olmaması", false),
                new RiskCatalogItem("2.2", "Ürünlerin nakde çevrilebilirliğinin (likiditesinin) yüksek olması", false),
                new RiskCatalogItem("2.3", "Yüksek hacimli işlemlere ve tek seferde yüksek tutarlarda işlem yapılmasına olanak sağlayan ürünler", false),
                new RiskCatalogItem("2.4", "Üçüncü tarafa yapılan ve üçüncü taraftan alınan ödemeler, Menkul Kıymetler", false),
                new RiskCatalogItem("2.5", "Komisyona dayalı işlemler", false),
                new RiskCatalogItem("2.6", "Yurtdışı yerleşik gerçek veya tüzel kişilerin yüksek montanlı alım satım işlemleri", false),
                new RiskCatalogItem("2.7", "İşlem sıklığı ve hacmi yüksek işlem ve transferler", false),
                new RiskCatalogItem("2.8", "Müşterilerin nakit yatırma veya çekme işlemleri gerçekleştirebilmesi", false),
                new RiskCatalogItem("3", "Coğrafi Risk Faktörleri", true),
                new RiskCatalogItem("3.1", "Yasaklı ve/veya riskli ülkelerde yerleşik ve/veya ilişkili müşterilerle (Gerçek Faydalanıcı dahil) faaliyet yürütülmesi", false),
                new RiskCatalogItem("3.2", "Sınır bölgelerinde faaliyet gösteren vakıf ve dernekler ile iş ilişkisine girilmesi", false),
                new RiskCatalogItem("3.3", "Uluslararası piyasalarda işlem sıklığının yüksek olması", false),
                new RiskCatalogItem("4", "Dağıtım Kanallarına İlişkin Risk Faktörleri", true),
                new RiskCatalogItem("4.1", "Müşteri ile doğrudan iletişim sağlanmadan gerçekleştirilebilecek işlemler", false),
                new RiskCatalogItem("4.2", "Uzaktan gerçekleştirilen işlemler", false),
                new RiskCatalogItem("4.3", "Müşteri bilgileri ile üçüncü kişi adına kurum yetkilileri ile iletişim sağlanmadan gerçekleştirilebilecek işlemler", false),
                new RiskCatalogItem("4.4", "Mobil/internet kanallarında yaşanan güvenlik ihlalleri, sistem kesintileri", false),
                new RiskCatalogItem("4.5", "Aynı IP adresinden ancak birbiri ile ilişkisi olmayan farklı müşteriler adına işlem yapmak üzere erişim yapılması", false)
        );
    }

    private static List<MeasureCatalogItem> buildMeasureCatalog() {
        return List.of(
                new MeasureCatalogItem("1", "Sunulan ürün ve hizmetler için SGA/TF/KİS riskini dikkate alan yazılı politika ve/veya prosedürlerin bulunması"),
                new MeasureCatalogItem("2", "MASAK ve yurtdışı SGA/TF/KİS, yaptırım kapsamındaki mevzuatın takibi yapılarak, sunulan ürün ve hizmetler için SGA/TF/KİS riskini dikkate alarak mevcut iç düzenlemelerin güncel tutulması"),
                new MeasureCatalogItem("3", "İç düzenlemelerin mevzuat değişikliğinden bağımsız en az yılda bir kez gözden geçirilmesi"),
                new MeasureCatalogItem("4", "SGA/TF/KİS eğitimlerinde riskli ürün/hizmetlerle ilgili alınması gereken tedbirlere ilişkin hususlara yer verilmesi"),
                new MeasureCatalogItem("5", "SGA/TF/KİS kapsamında farkındalığı artırma amaçlı, uyum dışı birimlerle (özellikle operasyonel ve satış ile müşteri ilişkilerinden sorumlu birimlerle) bilgi paylaşılması"),
                new MeasureCatalogItem("6", "SGA/TF/KİS konularında kuruluşların iç düzenlemelerine aykırı davranılması durumunda yaptırım uygulanmasına dönük yazılı kural olması"),
                new MeasureCatalogItem("7", "Eğitim materyalinin riskli ürün/hizmetlere ilişkin hususlar gözetilerek periyodik olarak gözden geçirilmesi/güncellenmesi"),
                new MeasureCatalogItem("8", "Yeni bir ürün, hizmet, kanal vs oluşumların, kullanıma sunulmadan önce SGA/TF/KİS riskleri açısından değerlendirmesinin yapılması ve Uyum görevlisinin ve uyum birimi personelinin ürün/hizmet riskleri konusunda gerekli güncel kaynaklara ulaşabilmesinin sağlanması"),
                new MeasureCatalogItem("9", "Riskli durumlarda sıkılaştırılmış tedbirler kapsamında tespit edilen riskle orantılı olarak ek bilgi/belge alınması"),
                new MeasureCatalogItem("10", "Riskli durumlarda tespit edilen riskle orantılı olarak sıkılaştırılmış tedbirler kapsamındaki diğer tedbirlerin uygulanması (Tedbirler Yönetmeliği Maddde 26/A d, e ve f bentleri)"),
                new MeasureCatalogItem("11", "Müşteri edinimi/işlem öncesi veya mevcut müşteri veri tabanında periyodik olarak yapılan sakıncalı liste kontrolü sonucunda, listeyle eşleşme çıkması durumunda işlemin engellenmesi/iş ilişkisinin sonlandırılması"),
                new MeasureCatalogItem("12", "Çift taraflı doğrulama kullanılacak şekilde ek güvenlik önlemleri alınması"),
                new MeasureCatalogItem("13", "Müşteri bazında sınırlama/kısıtlama olması"),
                new MeasureCatalogItem("14", "İzleme-kontrol faaliyetlerine ilişkin senaryoların periyodik olarak gözden geçirilmesi/güncellenmesi"),
                new MeasureCatalogItem("15", "İç kontrol ve/veya iç denetim faaliyetlerinde SGA/TF/KİS risklerinin dikkate alınması"),
                new MeasureCatalogItem("16", "Müşteri ediniminde müşteriler için kimlik tespit/teyit sürecine ilave KYC (Müşterini tanı) çerçevesinde risk değerlendirmesi yapılması (müşterilerin risk sınıflandırılmasına yönelik sorular sorulması, risk değerlendirmesi yapılması)"),
                new MeasureCatalogItem("17", "Müşteri ediniminde yüksek riskli değerlendirilen müşteriler için ayrıntılı durum değerlendirmesi (ek bilgiler) yapılması, ek onay süreçleri uygulanması (uyum, bir üst yönetici vs)"),
                new MeasureCatalogItem("18", "Yeni bir ürün, hizmet, kanal vs oluşumların, kullanıma sunulmadan sonra değişen risk algısıyla uyumlu bir şekilde SGA/TF/KİS riskleri açısından yeniden değerlendirmesinin yapılması"),
                new MeasureCatalogItem("19", "Müşterinin tetiklediği işlemlerin yazılım veya manuel araçlar aracılığı ile özel senaryolar üzerinden takip edilmesi"),
                new MeasureCatalogItem("20", "Gerçek faydalanıcının beyan edilenden farklı olduğu şüphesi oluştuğunda, gerçek faydalanıcının belirlenmesi için ek çalışma yapılması"),
                new MeasureCatalogItem("21", "Müşteri edinimi öncesinde ve periyodik olarak mevcut müşteri veri tabanında sakıncalı liste kontrolü yapılması"),
                new MeasureCatalogItem("22", "Müşteri işleminin uyum birimi dışındaki kurum personeli tarafından şüpheli bulunması durumunda konunun Uyum Birimi'ne bildirilmesi")
        );
    }
}
