package com.bondsphere.api;

import com.bondsphere.calendar.CalendarException;
import com.bondsphere.demand.DemandException;
import com.bondsphere.domain.InvalidTermSheetException;
import com.bondsphere.domain.ValidationError;
import com.bondsphere.marketdata.MarketDataException;
import com.bondsphere.pricing.PricingException;
import com.bondsphere.pricing.SettlementException;
import com.bondsphere.risk.RiskException;
import com.bondsphere.schedule.ScheduleException;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps domain and pricing exceptions to structured HTTP error payloads. */
@RestControllerAdvice
public class ApiExceptionHandler {

    public record ApiError(String category, String code, String message, List<ValidationError> details) {
    }

    @ExceptionHandler(InvalidTermSheetException.class)
    public ResponseEntity<ApiError> handleTermSheet(InvalidTermSheetException ex) {
        return ResponseEntity.badRequest().body(new ApiError(
                "TERM_SHEET_VALIDATION", "INVALID_TERM_SHEET", ex.getMessage(), ex.errors()));
    }

    @ExceptionHandler(PricingException.class)
    public ResponseEntity<ApiError> handlePricing(PricingException ex) {
        return ResponseEntity.unprocessableEntity().body(new ApiError(
                "PRICING", ex.reason().name(), ex.getMessage(), List.of()));
    }

    @ExceptionHandler(SettlementException.class)
    public ResponseEntity<ApiError> handleSettlement(SettlementException ex) {
        return ResponseEntity.unprocessableEntity().body(new ApiError(
                "SETTLEMENT", ex.reason().name(), ex.getMessage(), List.of()));
    }

    @ExceptionHandler(ScheduleException.class)
    public ResponseEntity<ApiError> handleSchedule(ScheduleException ex) {
        return ResponseEntity.unprocessableEntity().body(new ApiError(
                "SCHEDULE", ex.reason().name(), ex.getMessage(), List.of()));
    }

    @ExceptionHandler(MarketDataException.class)
    public ResponseEntity<ApiError> handleMarketData(MarketDataException ex) {
        return ResponseEntity.unprocessableEntity().body(new ApiError(
                "MARKET_DATA", ex.reason().name(), ex.getMessage(), List.of()));
    }

    @ExceptionHandler(RiskException.class)
    public ResponseEntity<ApiError> handleRisk(RiskException ex) {
        return ResponseEntity.badRequest().body(new ApiError(
                "RISK", ex.reason().name(), ex.getMessage(), List.of()));
    }

    @ExceptionHandler(DemandException.class)
    public ResponseEntity<ApiError> handleDemand(DemandException ex) {
        return ResponseEntity.badRequest().body(new ApiError(
                "DEMAND", ex.reason().name(), ex.getMessage(), List.of()));
    }

    @ExceptionHandler(CalendarException.class)
    public ResponseEntity<ApiError> handleCalendar(CalendarException ex) {
        return ResponseEntity.unprocessableEntity().body(new ApiError(
                "CALENDAR", ex.reason().name(), ex.getMessage(), List.of()));
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeParseException.class})
    public ResponseEntity<ApiError> handleBadInput(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiError(
                "INPUT", "MALFORMED_REQUEST", ex.getMessage(), List.of()));
    }
}
