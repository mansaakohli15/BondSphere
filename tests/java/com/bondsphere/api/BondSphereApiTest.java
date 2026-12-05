package com.bondsphere.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bondsphere.api.ApiDtos.BatchPriceRequest;
import com.bondsphere.api.ApiDtos.BondPriceRequest;
import com.bondsphere.api.ApiDtos.CurvePriceRequest;
import com.bondsphere.api.ApiDtos.DemandCompareRequest;
import com.bondsphere.api.ApiDtos.SolveYieldRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(classes = BondSphereWebApplication.class)
@AutoConfigureMockMvc
class BondSphereApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void healthSamplesAndDashboardServeCleanly() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/samples"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.curveSnapshot.curveId").value("SYNTHETIC-INR-DEMO"));

        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("BondSphere")));
    }

    @Test
    void priceAndSolveYieldRoundTripAndPersistToH2AuditLedger() throws Exception {
        BondPriceRequest priceReq = new BondPriceRequest(
                "DEMO-A", "1000", "1000", "0.085", "2026-01-01", "2030-01-01",
                "SEMIANNUAL", "ACT_ACT_ICMA", "MODIFIED_FOLLOWING",
                "2026-12-04", "0.0825", "SEMIANNUAL", "PERIODIC_COUPON_PERIOD",
                "1000000", List.of(new BigDecimal("-50"), new BigDecimal("50")));
        MvcResult priceRes = mockMvc.perform(post("/api/v1/bonds/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(priceReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invariantPassed").value(true))
                .andExpect(jsonPath("$.cleanPer100").value(100.65605579))
                .andReturn();

        JsonNode body = mapper.readTree(priceRes.getResponse().getContentAsString());
        String auditId = body.get("auditId").asText();
        String cleanStr = body.get("cleanPer100").asText();

        mockMvc.perform(get("/api/v1/audit?limit=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].auditId").value(auditId));

        mockMvc.perform(post("/api/v1/audit/" + auditId + "/replay"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.inputHashMatches").value(true))
                .andExpect(jsonPath("$.outputHashMatches").value(true))
                .andExpect(jsonPath("$.invariantsPassed").value(true));

        SolveYieldRequest solveReq = new SolveYieldRequest(
                "DEMO-A", "1000", "1000", "0.085", "2026-01-01", "2030-01-01",
                "SEMIANNUAL", "ACT_ACT_ICMA", "MODIFIED_FOLLOWING",
                "2026-12-04", cleanStr, "SEMIANNUAL", "PERIODIC_COUPON_PERIOD");
        mockMvc.perform(post("/api/v1/bonds/solve-yield")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(solveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solvedYield").value(0.0825));
    }

    @Test
    void curvePricingBatchAndDemandEndpointsWork() throws Exception {
        CurvePriceRequest curveReq = new CurvePriceRequest(
                "DEMO-A", "1000", "1000", "0.085", "2026-01-01", "2030-01-01",
                "SEMIANNUAL", "ACT_ACT_ICMA", "MODIFIED_FOLLOWING",
                "2026-12-04", "75", null, "1000000", "50", "-25", "25");
        mockMvc.perform(post("/api/v1/curves/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(curveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invariantPassed").value(true))
                .andExpect(jsonPath("$.keyRates", hasSize(11)))
                .andExpect(jsonPath("$.demandQuantityChangePct").isNumber());

        mockMvc.perform(post("/api/v1/batch/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(
                                new BatchPriceRequest(40, 4, true, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.succeededCount").value(40))
                .andExpect(jsonPath("$.failedCount").value(0));

        mockMvc.perform(get("/api/v1/demand/series/DEMO-A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instrumentId").value("DEMO-A"))
                .andExpect(jsonPath("$.observations", hasSize(40)));

        MvcResult demRes = mockMvc.perform(post("/api/v1/demand/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(
                                new DemandCompareRequest("DEMO-A", 100.0, 98.5))))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(mapper.readTree(demRes.getResponse().getContentAsString())
                .get("quantityChangeFraction").asDouble() > 0.0);
    }

    @Test
    void invalidTermSheetReturns400WithFieldErrors() throws Exception {
        BondPriceRequest invalid = new BondPriceRequest(
                "BAD ID", "-10", "1000", "0.085", "2030-01-01", "2026-01-01",
                "SEMIANNUAL", "ACT_ACT_ICMA", "UNADJUSTED",
                "2026-12-04", "0.08", "SEMIANNUAL", "PERIODIC_COUPON_PERIOD",
                null, null);
        mockMvc.perform(post("/api/v1/bonds/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TERM_SHEET"))
                .andExpect(jsonPath("$.details", hasSize(greaterThanOrEqualTo(3))));
    }
}
