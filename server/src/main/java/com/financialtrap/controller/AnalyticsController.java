package com.financialtrap.controller;

import com.financialtrap.repository.TransactionRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final TransactionRepository transactionRepository;

    public AnalyticsController(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @GetMapping("/spending-by-category")
    public List<Map<String, Object>> getSpendingByCategory(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        
        LocalDate fromDate = from != null ? LocalDate.parse(from) : LocalDate.now().minusDays(30);
        LocalDate toDate = to != null ? LocalDate.parse(to) : LocalDate.now();

        List<Object[]> rawCounts = transactionRepository.getCategorySummary(fromDate, toDate);
        return rawCounts.stream().map(row -> {
            Map<String, Object> map = new HashMap<>();
            map.put("category", row[0] != null ? row[0] : "Uncategorized");
            map.put("amount", row[1]);
            return map;
        }).collect(Collectors.toList());
    }

    @GetMapping("/spending-trend")
    public List<Map<String, Object>> getSpendingTrend(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        
        LocalDate fromDate = from != null ? LocalDate.parse(from) : LocalDate.now().minusDays(30);
        LocalDate toDate = to != null ? LocalDate.parse(to) : LocalDate.now();

        // Very basic impl: returning transactions grouped by month or week. 
        // For simplicity, we just aggregate total debit & credit per month-year within the range.
        var txList = transactionRepository.findByDateRange(fromDate, toDate);
        
        Map<String, double[]> monthlyAggregation = new TreeMap<>();
        DateTimeFormatter monthFormatter = DateTimeFormatter.ofPattern("MMM yyyy");

        for (var tx : txList) {
            String monthLabel = tx.getTransactionDate().format(monthFormatter);
            monthlyAggregation.putIfAbsent(monthLabel, new double[]{0.0, 0.0}); // index 0: credit, 1: debit
            
            double amt = tx.getAmount().doubleValue();
            if (tx.getTransactionType() == com.financialtrap.model.Transaction.TransactionType.CREDIT) {
                monthlyAggregation.get(monthLabel)[0] += amt;
            } else {
                monthlyAggregation.get(monthLabel)[1] += amt;
            }
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (var entry : monthlyAggregation.entrySet()) {
            Map<String, Object> map = new HashMap<>();
            map.put("label", entry.getKey());
            map.put("income", BigDecimal.valueOf(entry.getValue()[0]).setScale(2, java.math.RoundingMode.HALF_UP));
            map.put("expenses", BigDecimal.valueOf(entry.getValue()[1]).setScale(2, java.math.RoundingMode.HALF_UP));
            result.add(map);
        }
        return result;
    }
}
