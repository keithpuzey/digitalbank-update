package io.digisic.bank.platform.verticals;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/**
 * DigiPolicy: a Policy &amp; Control Hub (knowledge base). Four levels of depth (domain, policy, control, procedure) plus
 * articles and frameworks, a web of cross-references between every kind of node, and industry lenses
 * (Enterprise, Finance, Healthcare, Retail ...) tagged on the nodes. Built for capturing many different user journeys.
 */
@Component
public class PolicyVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static final String[] RELATIONS = { "Depends on", "Implements", "See also", "Evidence for", "Supersedes", "Escalates to" };

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("policy", "DigiPolicy", "Governance, Risk & Compliance", "fa-balance-scale", "#4a4fb5", "#171a47")
                .tagline("One hub for policies, controls and procedures")
                .intro("A professional knowledge base: browse domains, policies, controls and procedures, follow the cross-references between them, and filter everything by industry lens.")
                .highlight("Four levels of depth", "Cross-linked nodes", "Industry lenses", "Policy acknowledgement and exceptions");

        v.entity(EntityDef.catalog("lens", "kb_lens", "Industry lens", "Industry lenses", "fa-filter")
                .text("code", "Code").req().len(20)
                .text("name", "Name").req().len(60)
                .text("icon", "Icon").len(30).hide()
                .text("regulators", "Typical regulators").len(200)
                .area("description", "Description").len(500)
                .grid().title("name").subtitle("regulators")
                .search("name", "description", "regulators").list("name", "regulators", "description")
                .child("tag", "lens_id", "Everything tagged with this lens")
                .adminOnlyCreate().order("name"));

        v.entity(EntityDef.catalog("framework", "kb_framework", "Framework", "Frameworks", "fa-book")
                .text("code", "Code").req().len(20)
                .text("name", "Name").req().len(100)
                .text("issuer", "Issuer").len(100)
                .area("description", "Description").len(500)
                .title("name").list("code", "name", "issuer")
                .search("code", "name", "issuer", "description")
                .child("control", "framework_id", "Controls mapped to this framework")
                .child("xref", "t_framework_id", "Referenced by")
                .adminOnlyCreate().order("name"));

        v.entity(EntityDef.catalog("domain", "kb_domain", "Domain", "Domains", "fa-sitemap")
                .text("code", "Code").req().len(20)
                .text("name", "Name").req().len(100)
                .text("owner", "Owner").len(100)
                .area("summary", "Summary").len(500)
                .text("lenses", "Industry lenses").len(120)
                .grid().title("name").subtitle("lenses").badge("code")
                .search("code", "name", "summary", "lenses").list("code", "name", "owner", "lenses")
                .child("policy", "domain_id", "Policies in this domain")
                .child("tag", "domain_id", "Industry lenses")
                .child("xref", "t_domain_id", "Referenced by")
                .adminOnlyCreate().order("name"));

        v.entity(EntityDef.catalog("policy", "kb_policy", "Policy", "Policies", "fa-file-text-o")
                .text("code", "Code").req().len(20)
                .ref("domain_id", "Domain", "domain", "name").req()
                .text("title", "Title").req().len(140)
                .area("summary", "Summary").len(400)
                .area("body", "Policy statement").len(1500).hide()
                .select("lifecycle", "Lifecycle", "Published", "Under review", "Draft", "Retired").req()
                .text("version", "Version").len(10)
                .text("owner", "Owner").len(100)
                .date("review_due", "Next review")
                .text("lenses", "Industry lenses").len(120)
                .title("title").list("code", "title", "domain_id", "lifecycle", "lenses")
                .search("code", "title", "summary", "body", "lenses").facets("domain_id", "lifecycle")
                .child("control", "policy_id", "Controls under this policy")
                .child("article", "policy_id", "Guidance and articles")
                .child("xref", "policy_id", "Related nodes")
                .child("xref", "t_policy_id", "Referenced by")
                .child("tag", "policy_id", "Industry lenses")
                .cta("Acknowledge policy", "fa-check", "ack", "policy_id")
                .cta("Request an exception", "fa-flag", "exception", "policy_id")
                .adminOnlyCreate().order("code"));

        v.entity(EntityDef.catalog("control", "kb_control", "Control", "Controls", "fa-shield")
                .text("code", "Code").req().len(20)
                .ref("policy_id", "Policy", "policy", "title").req()
                .ref("framework_id", "Framework", "framework", "name")
                .text("title", "Title").req().len(140)
                .area("description", "Description").len(600)
                .select("control_type", "Type", "Preventive", "Detective", "Corrective").req()
                .select("frequency", "Frequency", "Continuous", "Daily", "Weekly", "Monthly", "Quarterly", "Semi-annual", "Annual", "Per event")
                .select("risk_level", "Risk level", "High", "Medium", "Low").req()
                .text("lenses", "Industry lenses").len(120)
                .title("title").list("code", "title", "control_type", "risk_level", "frequency")
                .search("code", "title", "description", "lenses").facets("control_type", "risk_level", "framework_id", "policy_id")
                .child("procedure", "control_id", "Procedures that carry out this control")
                .child("xref", "control_id", "Related nodes")
                .child("xref", "t_control_id", "Referenced by")
                .child("tag", "control_id", "Industry lenses")
                .cta("Request an exception", "fa-flag", "exception", "control_id")
                .adminOnlyCreate().order("code"));

        v.entity(EntityDef.catalog("procedure", "kb_procedure", "Procedure", "Procedures", "fa-list-ol")
                .text("code", "Code").req().len(20)
                .ref("control_id", "Control", "control", "title").req()
                .text("title", "Title").req().len(140)
                .area("steps", "Steps").len(1200)
                .text("role_owner", "Performed by").len(80)
                .intf("est_minutes", "Estimated minutes").range(1, 480)
                .text("lenses", "Industry lenses").len(120)
                .title("title").list("code", "title", "control_id", "role_owner", "est_minutes")
                .search("code", "title", "steps", "lenses").facets("control_id")
                .child("xref", "procedure_id", "Related nodes")
                .child("xref", "t_procedure_id", "Referenced by")
                .child("tag", "procedure_id", "Industry lenses")
                .adminOnlyCreate().order("code"));

        v.entity(EntityDef.catalog("article", "kb_article", "Article", "Knowledge articles", "fa-lightbulb-o")
                .text("code", "Code").req().len(20)
                .ref("policy_id", "Policy", "policy", "title")
                .text("title", "Title").req().len(140)
                .select("category", "Category", "Guidance", "FAQ", "How-to", "Template", "Case study").req()
                .area("body", "Article").len(1500)
                .text("lenses", "Industry lenses").len(120)
                .title("title").list("code", "title", "category", "policy_id", "lenses")
                .search("code", "title", "body", "lenses").facets("category", "policy_id")
                .child("feedback", "article_id", "Reader feedback")
                .child("xref", "article_id", "Related nodes")
                .child("xref", "t_article_id", "Referenced by")
                .child("tag", "article_id", "Industry lenses")
                .cta("Give feedback", "fa-comment-o", "feedback", "article_id")
                .adminOnlyCreate().order("code"));

        v.entity(EntityDef.catalog("xref", "kb_xref", "Cross-reference", "Cross-references", "fa-share-alt")
                .intro("Every link between two nodes in the hub. Open either end to keep navigating.")
                .select("relation", "Relation", RELATIONS).req()
                .ref("policy_id", "From policy", "policy", "title")
                .ref("control_id", "From control", "control", "title")
                .ref("procedure_id", "From procedure", "procedure", "title")
                .ref("article_id", "From article", "article", "title")
                .ref("t_domain_id", "To domain", "domain", "name")
                .ref("t_policy_id", "To policy", "policy", "title")
                .ref("t_control_id", "To control", "control", "title")
                .ref("t_procedure_id", "To procedure", "procedure", "title")
                .ref("t_article_id", "To article", "article", "title")
                .ref("t_framework_id", "To framework", "framework", "name")
                .title("relation")
                .list("relation", "policy_id", "control_id", "procedure_id", "article_id", "t_domain_id", "t_policy_id", "t_control_id", "t_procedure_id", "t_article_id", "t_framework_id")
                .facets("relation").systemOnly().order("id"));

        v.entity(EntityDef.catalog("tag", "kb_tag", "Lens tag", "Lens tags", "fa-tags")
                .intro("Pick an industry lens to see every domain, policy, control, procedure and article tagged with it.")
                .ref("lens_id", "Lens", "lens", "name").req()
                .ref("domain_id", "Domain", "domain", "name")
                .ref("policy_id", "Policy", "policy", "title")
                .ref("control_id", "Control", "control", "title")
                .ref("procedure_id", "Procedure", "procedure", "title")
                .ref("article_id", "Article", "article", "title")
                .title("lens_id")
                .list("lens_id", "domain_id", "policy_id", "control_id", "procedure_id", "article_id")
                .facets("lens_id").systemOnly().order("id"));

        v.entity(EntityDef.record("ack", "kb_ack", "Acknowledgement", "My acknowledgements", "fa-check-square-o")
                .statuses("ACKNOWLEDGED", "REVOKED")
                .ref("policy_id", "Policy", "policy", "title").req()
                .area("comment_text", "Comment").len(300)
                .title("policy_id").list("policy_id", "status", "created_at").createLabel("Acknowledge a policy")
                .action("revoke", "Withdraw acknowledgement", "fa-undo", "secondary", "REVOKED", "ACKNOWLEDGED"));

        v.entity(EntityDef.record("exception", "kb_exception", "Exception request", "Exception requests", "fa-flag-o")
                .statuses("SUBMITTED", "IN_REVIEW", "APPROVED", "REJECTED", "WITHDRAWN")
                .text("ref_no", "Reference").sys()
                .ref("policy_id", "Policy", "policy", "title").req()
                .ref("control_id", "Control", "control", "title")
                .text("title", "What do you need an exception for?").req().len(140)
                .area("justification", "Business justification").req().len(600)
                .date("expires_on", "Needed until").req()
                .area("decision_note", "Reviewer note").sys().len(300)
                .title("ref_no").list("ref_no", "title", "policy_id", "expires_on", "status", "created_at")
                .createLabel("Request an exception")
                .action("withdraw", "Withdraw", "fa-undo", "secondary", "WITHDRAWN", "SUBMITTED", "IN_REVIEW")
                .adminAction("review", "Start review", "fa-search", "info", "IN_REVIEW", "SUBMITTED")
                .adminAction("approve", "Approve", "fa-check", "success", "APPROVED", "IN_REVIEW")
                .adminAction("reject", "Reject", "fa-times", "danger", "REJECTED", "IN_REVIEW"));

        v.entity(EntityDef.record("feedback", "kb_feedback", "Feedback", "Article feedback", "fa-comments-o")
                .ref("article_id", "Article", "article", "title").req()
                .select("rating", "Was it helpful?", "Helpful", "Partly helpful", "Not helpful").req()
                .area("comment_text", "Comment").len(300)
                .title("article_id").list("article_id", "rating", "comment_text", "created_at").createLabel("Give feedback"));

        v.lookup("exception", "ref_no", "Find an exception request by reference");

        v.kpi("Domains", "fa-sitemap", "SELECT COUNT(*) FROM kb_domain")
         .kpi("Policies", "fa-file-text-o", "SELECT COUNT(*) FROM kb_policy WHERE lifecycle = 'Published'")
         .kpi("Controls", "fa-shield", "SELECT COUNT(*) FROM kb_control")
         .kpi("Procedures", "fa-list-ol", "SELECT COUNT(*) FROM kb_procedure")
         .kpi("Cross-references", "fa-share-alt", "SELECT COUNT(*) FROM kb_xref")
         .myKpi("My acknowledgements", "fa-check-square-o", "SELECT COUNT(*) FROM kb_ack WHERE username = ? AND status = 'ACKNOWLEDGED'")
         .myKpi("My exception requests", "fa-flag-o", "SELECT COUNT(*) FROM kb_exception WHERE username = ?");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("exception".equals(e.key)) {
            if (v.get("expires_on") instanceof java.sql.Date d && !d.toLocalDate().isAfter(LocalDate.now()))
                throw new PlatformException("Please choose an end date in the future.");
            v.put("ref_no", "EXC-" + LocalDate.now().getYear() + "-" + HookUtil.ref("", 6));
        }
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        if (!"exception".equals(e.key)) return;
        if ("approve".equals(a.key)) sets.put("decision_note", "Approved with compensating controls until the end date.");
        if ("reject".equals(a.key)) sets.put("decision_note", "Not approved. Please follow the standard procedure.");
    }

    // ------------------------------------------------------------------ demo content

    private static final String[][] LENSES = {
        { "ENT", "Enterprise", "Board, internal audit, ISO bodies", "Cross-industry policies that apply to every organisation." },
        { "FIN", "Finance", "SOX, FCA, FinCEN, PCI SSC", "Banking, payments and financial reporting obligations." },
        { "HLT", "Healthcare", "HIPAA, CQC, FDA", "Patient safety, clinical governance and health data protection." },
        { "RET", "Retail", "Trading standards, FSA, PCI SSC", "Stores, e-commerce, product safety and consumer protection." },
        { "PUB", "Public Sector", "Audit office, FOI regulators", "Accountability, transparency and public funds." },
        { "TEC", "Technology", "NIST, ISO, CISA", "Software delivery, cloud and security engineering." },
    };

    private static final String[][] FRAMEWORKS = {
        { "ISO27001", "ISO/IEC 27001:2022", "ISO / IEC", "International standard for information security management systems." },
        { "SOC2", "SOC 2 Trust Services Criteria", "AICPA", "Controls relevant to security, availability and confidentiality." },
        { "HIPAA", "HIPAA Security and Privacy Rules", "US HHS", "Safeguards for protected health information." },
        { "PCIDSS", "PCI DSS v4.0", "PCI Security Standards Council", "Requirements for organisations that handle payment card data." },
        { "SOX", "Sarbanes-Oxley Act s.404", "US Congress / SEC", "Internal control over financial reporting." },
        { "GDPR", "General Data Protection Regulation", "European Union", "Principles and rights for personal data processing." },
        { "NIST", "NIST Cybersecurity Framework 2.0", "NIST", "Outcomes for identifying, protecting, detecting, responding and recovering." },
    };

    private static final String[][] DOMAINS = {
        { "SEC", "Information Security", "Chief Information Security Officer", "Protecting systems, identities and information from misuse.", "Enterprise, Technology" },
        { "PRV", "Data Privacy and Protection", "Data Protection Officer", "Lawful, fair and secure handling of personal, health and payment data.", "Enterprise, Healthcare, Retail" },
        { "FIN", "Financial Controls and Reporting", "Chief Financial Officer", "Controls that keep money movements and financial statements accurate.", "Finance, Public Sector" },
        { "CLN", "Clinical and Patient Safety", "Chief Medical Officer", "Safe care, medication management and learning from incidents.", "Healthcare" },
        { "RET", "Retail and Consumer Operations", "Chief Operating Officer", "Product safety, fair pricing and protecting stock and customers.", "Retail" },
        { "TPR", "Third-Party and Supply Chain Risk", "Head of Procurement", "Choosing, onboarding and monitoring vendors and suppliers.", "Enterprise, Finance, Retail" },
        { "BCM", "Business Continuity and Resilience", "Head of Resilience", "Staying operational through outages, incidents and disasters.", "Enterprise, Finance, Healthcare" },
        { "ETH", "Ethics, Conduct and Speak-Up", "Chief Compliance Officer", "Doing the right thing and raising concerns safely.", "Enterprise, Public Sector" },
    };

    // code, domain, title, summary, lifecycle, version, owner, lenses
    private static final String[][] POLICIES = {
        { "POL-SEC-01", "SEC", "Acceptable Use of Information Systems", "What colleagues may and may not do with company devices, accounts and data.", "Published", "3.2", "IT Security", "Enterprise" },
        { "POL-SEC-02", "SEC", "Access Control and Identity", "Access is granted on a need-to-know basis, reviewed regularly and removed promptly.", "Published", "4.0", "IT Security", "Enterprise, Finance, Healthcare" },
        { "POL-SEC-03", "SEC", "Secure Software Development", "Security is built into design, code review, testing and release.", "Published", "2.1", "Engineering", "Technology, Enterprise" },
        { "POL-PRV-01", "PRV", "Personal Data Handling", "Principles for collecting, using, sharing and deleting personal data.", "Published", "5.0", "Privacy Office", "Enterprise, Retail, Healthcare" },
        { "POL-PRV-02", "PRV", "Health Information Privacy", "Extra protections for patient and health-related information.", "Published", "2.4", "Privacy Office", "Healthcare" },
        { "POL-PRV-03", "PRV", "Cardholder Data Protection", "How payment card data is stored, transmitted and masked.", "Under review", "1.8", "Payments Security", "Finance, Retail" },
        { "POL-FIN-01", "FIN", "Segregation of Duties", "No one person can initiate, approve and record the same transaction.", "Published", "3.0", "Finance Controls", "Finance, Enterprise" },
        { "POL-FIN-02", "FIN", "Anti-Money Laundering", "Know your customer, monitor activity and report suspicious transactions.", "Published", "6.1", "Compliance", "Finance" },
        { "POL-FIN-03", "FIN", "Financial Reporting Integrity", "Month-end close, reconciliations and sign-off requirements.", "Published", "2.2", "Group Finance", "Finance, Public Sector" },
        { "POL-CLN-01", "CLN", "Patient Safety Incident Management", "Report, investigate and learn from every patient safety event.", "Published", "4.3", "Quality and Safety", "Healthcare" },
        { "POL-CLN-02", "CLN", "Medication Management", "Prescribing, dispensing, checking and storing medicines safely.", "Published", "3.5", "Pharmacy", "Healthcare" },
        { "POL-RET-01", "RET", "Product Safety and Recalls", "Traceability and rapid recall of unsafe products.", "Published", "2.0", "Quality Assurance", "Retail" },
        { "POL-RET-02", "RET", "Pricing and Promotions Compliance", "Prices and offers must be accurate, approved and honoured.", "Draft", "0.9", "Commercial", "Retail" },
        { "POL-RET-03", "RET", "Loss Prevention", "Protecting stock from theft, damage and error.", "Published", "1.5", "Store Operations", "Retail" },
        { "POL-TPR-01", "TPR", "Vendor Onboarding and Due Diligence", "Risk-based checks before and during a vendor relationship.", "Published", "3.1", "Procurement", "Enterprise, Finance" },
        { "POL-TPR-02", "TPR", "Supplier Code of Conduct", "Labour, safety and environmental standards for suppliers.", "Published", "2.3", "Procurement", "Retail, Enterprise" },
        { "POL-BCM-01", "BCM", "Business Impact Analysis and Recovery", "Identify critical services and prove they can be recovered.", "Published", "2.6", "Resilience", "Enterprise, Finance, Healthcare" },
        { "POL-BCM-02", "BCM", "Incident Response", "How incidents are declared, triaged, escalated and reviewed.", "Published", "3.3", "Resilience", "Enterprise, Technology" },
        { "POL-ETH-01", "ETH", "Code of Conduct", "The standards of behaviour expected of everyone who works with us.", "Published", "7.0", "Compliance", "Enterprise" },
        { "POL-ETH-02", "ETH", "Speak-Up and Whistleblower Protection", "Raise concerns without fear of retaliation.", "Published", "3.0", "Compliance", "Enterprise, Public Sector" },
        { "POL-ETH-03", "ETH", "Gifts, Hospitality and Conflicts of Interest", "Declare, record and, where needed, decline offers and interests.", "Published", "2.2", "Compliance", "Enterprise, Finance, Public Sector" },
    };

    // code, policy, framework, title, description, type, frequency, risk, lenses
    private static final String[][] CONTROLS = {
        { "CTL-001", "POL-SEC-01", "ISO27001", "Acceptable use attestation", "Every colleague attests to the acceptable use policy each year.", "Preventive", "Annual", "Low", "Enterprise" },
        { "CTL-002", "POL-SEC-01", "NIST", "Endpoint monitoring", "Company devices report configuration and threat telemetry continuously.", "Detective", "Continuous", "Medium", "Enterprise, Technology" },
        { "CTL-003", "POL-SEC-02", "ISO27001", "Joiner, mover, leaver access provisioning", "Access follows HR events and is approved by the line manager.", "Preventive", "Per event", "High", "Enterprise, Finance" },
        { "CTL-004", "POL-SEC-02", "SOC2", "Quarterly user access review", "System owners confirm every user still needs their access.", "Detective", "Quarterly", "High", "Enterprise, Finance, Healthcare" },
        { "CTL-005", "POL-SEC-02", "NIST", "Privileged access management", "Admin rights are time-boxed, approved and recorded.", "Preventive", "Continuous", "High", "Enterprise, Technology" },
        { "CTL-006", "POL-SEC-03", "ISO27001", "Peer code review before merge", "No change reaches production without an independent review.", "Preventive", "Per event", "Medium", "Technology" },
        { "CTL-007", "POL-SEC-03", "NIST", "Dependency vulnerability scanning", "Open-source components are scanned for known vulnerabilities.", "Detective", "Daily", "High", "Technology, Enterprise" },
        { "CTL-008", "POL-PRV-01", "GDPR", "Records of processing activities", "A register of what personal data is processed and why.", "Detective", "Annual", "Medium", "Enterprise, Retail" },
        { "CTL-009", "POL-PRV-01", "GDPR", "Data subject request handling", "Access and deletion requests are answered within the legal deadline.", "Corrective", "Per event", "High", "Retail, Enterprise" },
        { "CTL-010", "POL-PRV-02", "HIPAA", "Minimum necessary access to patient records", "Staff see only the records they need for care.", "Preventive", "Continuous", "High", "Healthcare" },
        { "CTL-011", "POL-PRV-02", "HIPAA", "Audit of record access", "Unusual access to patient records is reviewed.", "Detective", "Monthly", "Medium", "Healthcare" },
        { "CTL-012", "POL-PRV-03", "PCIDSS", "Cardholder data tokenisation", "Card numbers are replaced by tokens at the point of capture.", "Preventive", "Continuous", "High", "Finance, Retail" },
        { "CTL-013", "POL-PRV-03", "PCIDSS", "Quarterly network segmentation test", "Confirms the cardholder environment is isolated.", "Detective", "Quarterly", "Medium", "Finance, Retail" },
        { "CTL-014", "POL-FIN-01", "SOX", "Dual approval for payments", "Payments above the limit need two independent approvers.", "Preventive", "Per event", "High", "Finance, Enterprise" },
        { "CTL-015", "POL-FIN-01", "SOX", "Conflicting role matrix review", "Reviews system roles that must not be held by the same person.", "Detective", "Semi-annual", "Medium", "Finance" },
        { "CTL-016", "POL-FIN-02", null, "Customer due diligence", "Identity and risk checks before an account is opened.", "Preventive", "Per event", "High", "Finance" },
        { "CTL-017", "POL-FIN-02", null, "Transaction monitoring alerts", "Rules flag unusual activity for investigation.", "Detective", "Daily", "High", "Finance" },
        { "CTL-018", "POL-FIN-03", "SOX", "Month-end reconciliation sign-off", "Balance sheet accounts are reconciled and signed off.", "Detective", "Monthly", "Medium", "Finance, Public Sector" },
        { "CTL-019", "POL-CLN-01", null, "Incident reporting within 24 hours", "Safety events are logged by the end of the next shift.", "Corrective", "Per event", "High", "Healthcare" },
        { "CTL-020", "POL-CLN-01", null, "Root cause analysis for serious events", "A structured review identifies causes and actions.", "Corrective", "Per event", "High", "Healthcare" },
        { "CTL-021", "POL-CLN-02", null, "Two-person medication check", "A second clinician verifies high-risk medicines before they are given.", "Preventive", "Per event", "High", "Healthcare" },
        { "CTL-022", "POL-CLN-02", null, "Controlled drug stock count", "Stock is counted and reconciled to the register.", "Detective", "Daily", "Medium", "Healthcare" },
        { "CTL-023", "POL-RET-01", null, "Supplier batch traceability", "Every delivery is recorded against its batch and supplier.", "Preventive", "Per event", "High", "Retail" },
        { "CTL-024", "POL-RET-01", null, "Recall execution drill", "A mock recall tests how fast stock can be withdrawn.", "Corrective", "Annual", "Medium", "Retail" },
        { "CTL-025", "POL-RET-02", null, "Price change approval", "Price changes are approved before they reach shelves and web.", "Preventive", "Per event", "Medium", "Retail" },
        { "CTL-026", "POL-RET-03", null, "Cycle count of high-shrink items", "Frequent counts of items most likely to go missing.", "Detective", "Weekly", "Low", "Retail" },
        { "CTL-027", "POL-TPR-01", "ISO27001", "Vendor security questionnaire", "Vendors answer a standard security and privacy questionnaire.", "Preventive", "Per event", "Medium", "Enterprise, Finance" },
        { "CTL-028", "POL-TPR-01", "SOC2", "Annual vendor assurance report review", "Independent reports for critical vendors are reviewed.", "Detective", "Annual", "Medium", "Enterprise, Finance" },
        { "CTL-029", "POL-TPR-02", null, "Supplier audit programme", "Sample supplier sites are audited against the code of conduct.", "Detective", "Annual", "Medium", "Retail, Enterprise" },
        { "CTL-030", "POL-BCM-01", "ISO27001", "Annual recovery test", "Critical services are recovered in a live exercise.", "Detective", "Annual", "High", "Enterprise, Finance, Healthcare" },
        { "CTL-031", "POL-BCM-02", "NIST", "Incident severity triage", "Every incident is rated and routed within 15 minutes.", "Corrective", "Per event", "High", "Enterprise, Technology" },
        { "CTL-032", "POL-ETH-01", null, "Annual code of conduct training", "Everyone completes and passes the training.", "Preventive", "Annual", "Low", "Enterprise" },
        { "CTL-033", "POL-ETH-02", null, "Confidential reporting hotline", "An independent line for raising concerns.", "Detective", "Continuous", "Medium", "Enterprise, Public Sector" },
        { "CTL-034", "POL-ETH-03", null, "Gifts and hospitality register", "Offers above the threshold are recorded and reviewed.", "Detective", "Per event", "Low", "Finance, Public Sector" },
    };

    // code, control, title, steps, performed by, minutes, lenses
    private static final String[][] PROCEDURES = {
        { "PRC-001", "CTL-003", "Grant access to a new starter", "1. Receive the HR start notice. 2. Create the identity. 3. Assign the role bundle. 4. Line manager approves. 5. Notify the starter.", "IT Service Desk", "20", "Enterprise, Finance" },
        { "PRC-002", "CTL-003", "Remove access for a leaver", "1. Receive the HR leaver notice. 2. Disable accounts on the last day. 3. Recover devices. 4. Confirm removal in each system.", "IT Service Desk", "30", "Enterprise, Finance" },
        { "PRC-003", "CTL-004", "Run a quarterly access review", "1. Export user lists. 2. Send to system owners. 3. Chase unanswered reviews. 4. Remove access flagged. 5. File the evidence.", "System Owner", "90", "Enterprise, Finance, Healthcare" },
        { "PRC-004", "CTL-005", "Request privileged access", "1. Raise a ticket with the reason. 2. Approver confirms. 3. Access is issued for up to 4 hours. 4. Session is recorded.", "Administrator", "15", "Enterprise, Technology" },
        { "PRC-005", "CTL-007", "Triage a critical vulnerability", "1. Confirm the finding. 2. Assess exposure. 3. Assign an owner. 4. Patch or mitigate within 7 days. 5. Re-scan.", "Security Engineer", "60", "Technology" },
        { "PRC-006", "CTL-009", "Respond to a subject access request", "1. Verify identity. 2. Search all systems. 3. Redact third-party data. 4. Reply within one month.", "Privacy Analyst", "120", "Retail, Enterprise" },
        { "PRC-007", "CTL-010", "Break-glass access to a patient record", "1. Select break-glass. 2. State the clinical reason. 3. Access is logged and flagged for review.", "Clinician", "5", "Healthcare" },
        { "PRC-008", "CTL-012", "Rotate tokenisation keys", "1. Schedule the window. 2. Generate new keys. 3. Re-encrypt the vault. 4. Verify sample tokens.", "Payments Engineer", "180", "Finance, Retail" },
        { "PRC-009", "CTL-014", "Approve a high-value payment", "1. Open the payment batch. 2. Check supporting invoices. 3. Second approver releases. 4. File the approval record.", "Finance Approver", "15", "Finance, Enterprise" },
        { "PRC-010", "CTL-016", "Onboard a customer (KYC)", "1. Collect identity documents. 2. Screen against watchlists. 3. Assign a risk rating. 4. Approve or escalate.", "Onboarding Analyst", "45", "Finance" },
        { "PRC-011", "CTL-017", "Investigate a monitoring alert", "1. Open the alert. 2. Review the customer profile. 3. Decide: clear or escalate. 4. Record the rationale.", "Financial Crime Analyst", "40", "Finance" },
        { "PRC-012", "CTL-018", "Complete the month-end close checklist", "1. Post accruals. 2. Reconcile accounts. 3. Review variances. 4. Controller signs off.", "Accountant", "240", "Finance, Public Sector" },
        { "PRC-013", "CTL-019", "Report a patient safety incident", "1. Make the patient safe. 2. Open the incident form. 3. Describe what happened. 4. Submit before end of shift.", "Clinician", "10", "Healthcare" },
        { "PRC-014", "CTL-020", "Conduct a root cause analysis", "1. Assemble the review team. 2. Build the timeline. 3. Identify contributing factors. 4. Agree actions.", "Quality Lead", "180", "Healthcare" },
        { "PRC-015", "CTL-021", "Perform a two-person medication check", "1. Check patient and drug. 2. Verify dose and route. 3. Second clinician repeats the check. 4. Both sign.", "Nurse", "5", "Healthcare" },
        { "PRC-016", "CTL-023", "Trace a product batch", "1. Enter the batch code. 2. List suppliers and stores. 3. Export the movement history.", "Quality Analyst", "30", "Retail" },
        { "PRC-017", "CTL-024", "Run a product recall", "1. Confirm the hazard. 2. Notify regulators. 3. Pull stock from stores and web. 4. Contact customers. 5. Report closure.", "Recall Coordinator", "480", "Retail" },
        { "PRC-018", "CTL-025", "Change a shelf price", "1. Submit the change. 2. Category manager approves. 3. Labels and web update together.", "Category Manager", "20", "Retail" },
        { "PRC-019", "CTL-026", "Run a cycle count", "1. Print the count sheet. 2. Count without looking at system stock. 3. Investigate variances.", "Store Colleague", "45", "Retail" },
        { "PRC-020", "CTL-027", "Assess a new vendor", "1. Classify vendor risk. 2. Send the questionnaire. 3. Score answers. 4. Approve, mitigate or decline.", "Procurement Analyst", "90", "Enterprise, Finance" },
        { "PRC-021", "CTL-030", "Run a recovery test", "1. Agree scope. 2. Fail over the service. 3. Measure recovery time. 4. Record gaps and actions.", "Resilience Manager", "360", "Enterprise, Finance, Healthcare" },
        { "PRC-022", "CTL-031", "Declare and triage an incident", "1. Name an incident lead. 2. Rate severity. 3. Open the bridge. 4. Update stakeholders every 30 minutes.", "Incident Lead", "15", "Enterprise, Technology" },
        { "PRC-023", "CTL-033", "Handle a speak-up report", "1. Acknowledge within 2 days. 2. Assess and assign an investigator. 3. Protect the reporter. 4. Report the outcome.", "Compliance Officer", "120", "Enterprise, Public Sector" },
        { "PRC-024", "CTL-034", "Record a gift or hospitality offer", "1. Open the register. 2. Enter the giver, value and reason. 3. Manager approves or declines.", "Any colleague", "10", "Finance, Public Sector" },
    };

    // code, policy, title, category, body, lenses
    private static final String[][] ARTICLES = {
        { "KB-001", "POL-SEC-02", "Why was my access removed?", "FAQ", "Access is removed after a role change, 90 days of inactivity or a failed quarterly review. Ask your manager to re-request it.", "Enterprise" },
        { "KB-002", "POL-SEC-02", "How to request access to a system", "How-to", "Open the service catalogue, pick the system and role, add your reason and submit. Your manager approves within two working days.", "Enterprise" },
        { "KB-003", "POL-PRV-01", "What counts as personal data?", "Guidance", "Anything that identifies a person on its own or with other data: names, emails, device IDs, order history and location.", "Enterprise, Retail" },
        { "KB-004", "POL-PRV-02", "Can I look up a colleague's patient record?", "FAQ", "No. Access is for care only. Every lookup is logged and reviewed monthly.", "Healthcare" },
        { "KB-005", "POL-PRV-03", "Handling card numbers in support tickets", "Guidance", "Never write a full card number in a ticket. Ask the customer to use the secure payment link.", "Finance, Retail" },
        { "KB-006", "POL-FIN-01", "Case study: a split invoice caught by dual approval", "Case study", "An invoice was split into three to stay under the limit. The second approver spotted the pattern and stopped the payment.", "Finance, Enterprise" },
        { "KB-007", "POL-FIN-02", "Red flags for suspicious activity", "Guidance", "Rapid movement of funds, unexplained cash, and activity that does not fit the customer profile should be reported.", "Finance" },
        { "KB-008", "POL-CLN-01", "Filing an incident report in five minutes", "How-to", "Have the patient ID, time and a brief factual description ready. Do not assign blame in the form.", "Healthcare" },
        { "KB-009", "POL-RET-01", "Template: recall notice to customers", "Template", "A plain-language notice: what product, what hazard, what to do, how to get a refund, who to call.", "Retail" },
        { "KB-010", "POL-RET-02", "Can a store match a competitor's price?", "FAQ", "Only when the category manager approves and the match is recorded in the pricing system.", "Retail" },
        { "KB-011", "POL-TPR-01", "Template: vendor due diligence checklist", "Template", "Ownership, financial health, security posture, privacy, sub-contractors and exit plan.", "Enterprise, Finance" },
        { "KB-012", "POL-BCM-02", "Severity levels explained", "Guidance", "Sev 1: customers cannot use a critical service. Sev 2: major degradation. Sev 3: minor impact. Sev 4: no impact.", "Enterprise, Technology" },
        { "KB-013", "POL-ETH-02", "Will I be protected if I speak up?", "FAQ", "Yes. Retaliation is a disciplinary offence and reports can be made anonymously.", "Enterprise, Public Sector" },
        { "KB-014", "POL-ETH-03", "Can I accept a gift from a supplier?", "FAQ", "Small items of token value are fine. Anything above the threshold, or offered during a tender, must be declined and recorded.", "Finance, Public Sector" },
        { "KB-015", null, "How the Policy and Control Hub is organised", "Guidance", "Domains contain policies, policies contain controls and controls are carried out by procedures. Use industry lenses to narrow the view.", "Enterprise" },
    };

    // from code, relation, to code
    private static final String[][] XREFS = {
        { "POL-SEC-02", "Depends on", "POL-SEC-01" }, { "POL-SEC-03", "See also", "POL-SEC-02" }, { "POL-PRV-01", "See also", "POL-PRV-02" },
        { "POL-PRV-02", "Depends on", "POL-SEC-02" }, { "POL-PRV-03", "Depends on", "POL-SEC-02" }, { "POL-FIN-01", "Depends on", "POL-SEC-02" },
        { "POL-FIN-02", "See also", "POL-ETH-03" }, { "POL-CLN-01", "Escalates to", "POL-BCM-02" }, { "POL-CLN-02", "See also", "POL-CLN-01" },
        { "POL-RET-01", "Depends on", "POL-TPR-02" }, { "POL-RET-03", "See also", "POL-ETH-01" }, { "POL-TPR-01", "See also", "POL-PRV-01" },
        { "POL-BCM-02", "Depends on", "POL-BCM-01" }, { "POL-ETH-02", "See also", "POL-ETH-01" }, { "POL-ETH-03", "Depends on", "POL-ETH-01" },
        { "POL-PRV-01", "See also", "FW-GDPR" }, { "POL-PRV-02", "See also", "FW-HIPAA" }, { "POL-PRV-03", "See also", "FW-PCIDSS" }, { "POL-FIN-03", "See also", "FW-SOX" },
        { "POL-TPR-01", "See also", "DOM-BCM" }, { "POL-RET-01", "See also", "DOM-TPR" }, { "POL-ETH-01", "See also", "DOM-SEC" },
        { "CTL-004", "Evidence for", "POL-SEC-02" }, { "CTL-005", "Depends on", "CTL-003" }, { "CTL-009", "See also", "KB-003" }, { "CTL-010", "See also", "CTL-011" },
        { "CTL-012", "See also", "PRC-008" }, { "CTL-014", "See also", "CTL-015" }, { "CTL-017", "Escalates to", "PRC-011" }, { "CTL-019", "Escalates to", "CTL-020" },
        { "CTL-021", "See also", "CTL-022" }, { "CTL-023", "Depends on", "CTL-029" }, { "CTL-024", "See also", "KB-009" }, { "CTL-027", "See also", "CTL-028" },
        { "CTL-030", "Depends on", "POL-BCM-02" }, { "CTL-033", "See also", "PRC-023" }, { "CTL-002", "See also", "CTL-007" }, { "CTL-016", "See also", "KB-007" },
        { "PRC-001", "Implements", "CTL-003" }, { "PRC-002", "Implements", "CTL-003" }, { "PRC-001", "See also", "KB-002" }, { "PRC-003", "Implements", "CTL-004" },
        { "PRC-004", "Implements", "CTL-005" }, { "PRC-005", "Escalates to", "PRC-022" }, { "PRC-006", "See also", "POL-PRV-01" }, { "PRC-007", "See also", "CTL-011" },
        { "PRC-009", "Implements", "CTL-014" }, { "PRC-010", "See also", "POL-FIN-02" }, { "PRC-013", "Escalates to", "PRC-014" }, { "PRC-013", "See also", "KB-008" },
        { "PRC-015", "Implements", "CTL-021" }, { "PRC-017", "See also", "KB-009" }, { "PRC-017", "Depends on", "PRC-016" }, { "PRC-018", "See also", "POL-RET-02" },
        { "PRC-020", "See also", "KB-011" }, { "PRC-021", "See also", "PRC-022" }, { "PRC-022", "See also", "KB-012" }, { "PRC-024", "See also", "KB-014" },
        { "KB-001", "See also", "PRC-002" }, { "KB-002", "See also", "PRC-001" }, { "KB-004", "See also", "CTL-010" }, { "KB-005", "See also", "CTL-012" },
        { "KB-006", "See also", "CTL-014" }, { "KB-007", "See also", "CTL-017" }, { "KB-010", "See also", "CTL-025" }, { "KB-013", "See also", "PRC-023" },
        { "KB-015", "See also", "DOM-SEC" }, { "KB-015", "See also", "DOM-PRV" }, { "KB-015", "See also", "DOM-FIN" }, { "KB-015", "See also", "DOM-CLN" },
        { "KB-015", "See also", "DOM-RET" }, { "KB-015", "See also", "DOM-TPR" }, { "KB-015", "See also", "DOM-BCM" }, { "KB-015", "See also", "DOM-ETH" },
    };

    @Override
    public void seed(Seeder s) {
        // code -> { entity, id }
        Map<String, Object[]> nodes = new HashMap<>();
        Map<String, Long> lens = new HashMap<>();
        for (String[] r : LENSES)
            lens.put(r[1], s.add("lens", "code", r[0], "name", r[1], "regulators", r[2], "description", r[3]));
        for (String[] r : FRAMEWORKS)
            nodes.put("FW-" + r[0], new Object[] { "framework", s.add("framework", "code", r[0], "name", r[1], "issuer", r[2], "description", r[3]) });
        for (String[] r : DOMAINS) {
            long id = s.add("domain", "code", r[0], "name", r[1], "owner", r[2], "summary", r[3], "lenses", r[4]);
            nodes.put("DOM-" + r[0], new Object[] { "domain", id });
            tag(s, lens, r[4], "domain_id", id);
        }
        for (String[] r : POLICIES) {
            long dom = (Long) nodes.get("DOM-" + r[1])[1];
            String body = r[3] + " This policy applies to all colleagues and contractors. Exceptions must be requested through the hub, approved by the policy owner and reviewed at expiry. Non-compliance may lead to disciplinary action.";
            long id = s.add("policy", "code", r[0], "domain_id", dom, "title", r[2], "summary", r[3], "body", body, "lifecycle", r[4], "version", r[5], "owner", r[6],
                    "review_due", s.day(s.between(20, 330)), "lenses", r[7]);
            nodes.put(r[0], new Object[] { "policy", id });
            tag(s, lens, r[7], "policy_id", id);
        }
        for (String[] r : CONTROLS) {
            long pol = (Long) nodes.get(r[1])[1];
            Object fw = r[2] == null ? null : nodes.get("FW-" + r[2])[1];
            long id = fw == null
                    ? s.add("control", "code", r[0], "policy_id", pol, "title", r[3], "description", r[4], "control_type", r[5], "frequency", r[6], "risk_level", r[7], "lenses", r[8])
                    : s.add("control", "code", r[0], "policy_id", pol, "framework_id", fw, "title", r[3], "description", r[4], "control_type", r[5], "frequency", r[6], "risk_level", r[7], "lenses", r[8]);
            nodes.put(r[0], new Object[] { "control", id });
            tag(s, lens, r[8], "control_id", id);
        }
        for (String[] r : PROCEDURES) {
            long ctl = (Long) nodes.get(r[1])[1];
            long id = s.add("procedure", "code", r[0], "control_id", ctl, "title", r[2], "steps", r[3], "role_owner", r[4], "est_minutes", Integer.parseInt(r[5]), "lenses", r[6]);
            nodes.put(r[0], new Object[] { "procedure", id });
            tag(s, lens, r[6], "procedure_id", id);
        }
        for (String[] r : ARTICLES) {
            long id = r[1] == null
                    ? s.add("article", "code", r[0], "title", r[2], "category", r[3], "body", r[4], "lenses", r[5])
                    : s.add("article", "code", r[0], "policy_id", nodes.get(r[1])[1], "title", r[2], "category", r[3], "body", r[4], "lenses", r[5]);
            nodes.put(r[0], new Object[] { "article", id });
            tag(s, lens, r[5], "article_id", id);
        }
        for (String[] x : XREFS) {
            Object[] from = nodes.get(x[0]), to = nodes.get(x[2]);
            if (from == null || to == null) continue;
            s.add("xref", "relation", x[1], fromCol((String) from[0]), from[1], toCol((String) to[0]), to[1]);
        }
    }

    private static String fromCol(String entity) { return entity + "_id"; }
    private static String toCol(String entity) { return "t_" + entity + "_id"; }

    private static void tag(Seeder s, Map<String, Long> lens, String lenses, String column, long id) {
        for (String name : lenses.split(",")) {
            Long l = lens.get(name.trim());
            if (l != null) s.add("tag", "lens_id", l, column, id);
        }
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> pol = s.store.jdbc().queryForList("SELECT id FROM kb_policy WHERE lifecycle = 'Published' ORDER BY code");
        List<Map<String, Object>> art = s.store.jdbc().queryForList("SELECT id FROM kb_article ORDER BY code");
        List<Map<String, Object>> ctl = s.store.jdbc().queryForList("SELECT id FROM kb_control ORDER BY code");
        if (pol.size() < 3 || art.size() < 2 || ctl.isEmpty()) return;
        s.add("ack", "username", u, "created_at", s.minutesAgo(60 * 24 * 40), "status", "ACKNOWLEDGED", "policy_id", pol.get(0).get("id"), "comment_text", "Read and understood.");
        s.add("ack", "username", u, "created_at", s.minutesAgo(60 * 24 * 12), "status", "ACKNOWLEDGED", "policy_id", pol.get(1).get("id"));
        s.add("exception", "username", u, "created_at", s.minutesAgo(60 * 24 * 5), "status", "IN_REVIEW", "ref_no", "EXC-" + LocalDate.now().getYear() + "-" + s.code("", 6),
                "policy_id", pol.get(2).get("id"), "control_id", ctl.get(0).get("id"), "title", "Temporary access for a migration project",
                "justification", "A contractor needs elevated access for six weeks to complete a data migration.", "expires_on", s.day(45));
        s.add("feedback", "username", u, "created_at", s.minutesAgo(60 * 24 * 2), "article_id", art.get(0).get("id"), "rating", "Helpful", "comment_text", "Clear and quick to find.");
    }
}
