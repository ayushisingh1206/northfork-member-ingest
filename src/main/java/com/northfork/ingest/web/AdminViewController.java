package com.northfork.ingest.web;

import com.northfork.ingest.domain.IngestRun;
import com.northfork.ingest.service.MemberQueryService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

@RestController
public class AdminViewController {

    private final MemberQueryService queryService;

    public AdminViewController(MemberQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping(value = {"/", "/admin"}, produces = MediaType.TEXT_HTML_VALUE)
    public String adminView() {
        MemberQueryService.SystemSummary s = queryService.getSummary();
        StringBuilder rows = new StringBuilder();
        for (MemberQueryService.CareManagerSummary cm : s.careManagers()) {
            rows.append("<tr><td>").append(esc(cm.careManager()))
                .append("</td><td>").append(cm.total())
                .append("</td><td>").append(cm.contactable())
                .append("</td><td>").append(cm.reachable())
                .append("</td><td>").append(cm.suppressed())
                .append("</td><td>").append(cm.openGapMembers())
                .append("</td></tr>");
        }
        IngestRun r = s.latestRun();
        String runInfo = (r == null) ? "No ingest runs recorded yet."
                : esc(r.getRunId()) + " | " + esc(r.getStatus()) + " | schema=" + esc(r.getSourceVersion())
                  + " | read=" + r.getMembersRead() + " ins=" + r.getMembersInserted()
                  + " upd=" + r.getMembersUpdated() + " unch=" + r.getMembersUnchanged()
                  + " gaps_closed=" + r.getGapsClosed() + " rejects=" + r.getRecordsRejected();

        return "<!doctype html><html><head><meta charset='utf-8'><title>Northfork Member Ingest</title>"
                + "<style>body{font-family:system-ui,sans-serif;max-width:960px;margin:2rem auto;padding:0 1rem;color:#111}"
                + ".grid{display:grid;grid-template-columns:repeat(4,1fr);gap:12px;margin:1rem 0}"
                + ".card{border:1px solid #ddd;border-radius:8px;padding:12px}.val{font-size:1.5rem;font-weight:700}"
                + "table{width:100%;border-collapse:collapse;margin-top:1rem}th,td{border:1px solid #ddd;padding:8px;text-align:left}"
                + "th{background:#f5f5f5}a{margin-right:12px}</style></head><body>"
                + "<h1>Northfork Health Partners ACO - Member Ingest Status</h1>"
                + "<p>Tenant: <strong>" + esc(s.tenantId()) + "</strong> | Latest run: <code>" + runInfo + "</code></p>"
                + "<div class='grid'>"
                + card("Total Golden Members", s.totalMembers())
                + card("Contactable", s.contactableMembers())
                + card("Suppressed", s.suppressedMembers())
                + card("Logged Outcomes", s.totalOutcomes())
                + card("Deceased (Suppressed)", s.deceasedCount())
                + card("Do Not Contact", s.doNotContactCount())
                + card("Invalid Phone", s.invalidPhoneCount())
                + card("Wrong Number", s.wrongNumberCount())
                + "</div>"
                + "<h2>Care Manager Rollup</h2>"
                + "<table><thead><tr><th>Care Manager</th><th>Total</th><th>Contactable</th>"
                + "<th>Reachable</th><th>Suppressed</th><th>With Open Gaps</th></tr></thead>"
                + "<tbody>" + rows + "</tbody></table>"
                + "<h2>API Endpoints</h2><p>"
                + "<a href='/healthz'>/healthz</a>"
                + "<a href='/readyz'>/readyz</a>"
                + "<a href='/v1/summary'>/v1/summary</a>"
                + "<a href='/v1/members/prioritized'>/v1/members/prioritized</a>"
                + "<a href='/v1/members/suppressed'>/v1/members/suppressed</a>"
                + "<a href='/v1/outcomes'>/v1/outcomes</a>"
                + "<a href='/v1/ingest/runs'>/v1/ingest/runs</a>"
                + "<a href='/v1/ingest/rejects'>/v1/ingest/rejects</a>"
                + "</p></body></html>";
    }

    private String card(String label, long value) {
        return "<div class='card'><div>" + esc(label) + "</div><div class='val'>" + value + "</div></div>";
    }

    private String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }
}
