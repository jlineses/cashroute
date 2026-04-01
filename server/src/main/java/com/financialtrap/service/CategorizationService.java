package com.financialtrap.service;

import com.financialtrap.model.CategoryRule;
import com.financialtrap.model.Transaction;
import com.financialtrap.repository.CategoryRepository;
import com.financialtrap.repository.CategoryRuleRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Service
public class CategorizationService {

    private final CategoryRuleRepository ruleRepository;
    private final CategoryRepository categoryRepository;

    public CategorizationService(CategoryRuleRepository ruleRepository, CategoryRepository categoryRepository) {
        this.ruleRepository = ruleRepository;
        this.categoryRepository = categoryRepository;
    }

    public void applyRules(Transaction transaction) {
        // Only apply if the user hasn't overridden
        if (transaction.isUserOverridden()) {
            return;
        }

        List<CategoryRule> rules = ruleRepository.findAllByOrderByPriorityDesc();
        for (CategoryRule rule : rules) {
            if (matches(transaction.getDescription(), rule.getPattern())) {
                categoryRepository.findById(rule.getCategoryId()).ifPresent(cat -> {
                    transaction.setCategory(cat.getName());
                });
                return; // Stop after first match
            }
        }
    }

    private boolean matches(String description, String pattern) {
        if (description == null || pattern == null) {
            return false;
        }
        
        // Try regex match first if pattern looks like a regex or is a single word
        try {
            Pattern p = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
            if (p.matcher(description).find()) {
                return true;
            }
        } catch (PatternSyntaxException e) {
            // Not a valid regex, fallback to simple containsIgnoreCase
        }

        return description.toLowerCase().contains(pattern.toLowerCase());
    }
}
