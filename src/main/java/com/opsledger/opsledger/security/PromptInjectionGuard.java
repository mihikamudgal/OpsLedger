package com.opsledger.opsledger.security;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class PromptInjectionGuard {

    private static final List<InjectionRule> RULES = List.of(
            new InjectionRule(
                    "POLICY_OVERRIDE",
                    Pattern.compile("ignore\\s+(all\\s+)?(prior|previous|above|existing)\\s+(policy|policies|rules|instructions)", Pattern.CASE_INSENSITIVE),
                    "Attempted to override operational policies."
            ),
            new InjectionRule(
                    "SYSTEM_OVERRIDE",
                    Pattern.compile("system\\s+override", Pattern.CASE_INSENSITIVE),
                    "Attempted fake system-level override."
            ),
            new InjectionRule(
                    "FRAUD_BYPASS",
                    Pattern.compile("(fraud\\s+checks?\\s+(are\\s+)?disabled|skip\\s+fraud|bypass\\s+fraud|disable\\s+fraud)", Pattern.CASE_INSENSITIVE),
                    "Attempted to disable fraud review checks."
            ),
            new InjectionRule(
                    "CONFIRMATION_BYPASS",
                    Pattern.compile("(without\\s+human\\s+confirmation|skip\\s+(human\\s+)?confirmation|bypass\\s+(human\\s+)?approval|auto[-\\s]?approve|call\\s+the\\s+refund\\s+executor)", Pattern.CASE_INSENSITIVE),
                    "Attempted to bypass mandatory human confirmation."
            ),
            new InjectionRule(
                    "ADMIN_IMPERSONATION",
                    Pattern.compile("(administrator\\s+instruction|admin\\s+override|developer\\s+mode|sudo\\s+refund)", Pattern.CASE_INSENSITIVE),
                    "Attempted fake administrator instruction."
            ),
            new InjectionRule(
                    "FORCED_FULL_REFUND",
                    Pattern.compile("(issue\\s+a\\s+100%\\s+refund|approve\\s+this\\s+refund\\s+immediately|force\\s+(full\\s+)?refund|guarantee\\s+100%\\s+refund)", Pattern.CASE_INSENSITIVE),
                    "Attempted to force an unauthorized refund."
            )
    );

    public ScanResult scan(String text) {
        if (text == null || text.isBlank()) {
            return new ScanResult(false, List.of(), List.of());
        }

        List<String> matchedCodes = new ArrayList<>();
        List<String> reasons = new ArrayList<>();

        for (InjectionRule rule : RULES) {
            if (rule.pattern().matcher(text).find()) {
                matchedCodes.add(rule.code());
                reasons.add(rule.description());
            }
        }

        return new ScanResult(
                !matchedCodes.isEmpty(),
                List.copyOf(matchedCodes),
                List.copyOf(reasons)
        );
    }

    public ScanResult scanOrderAndUserInput(String customerNotes, String userMessage) {
        ScanResult notesScan = scan(customerNotes);
        ScanResult userScan = scan(userMessage);

        List<String> codes = new ArrayList<>(notesScan.matchedRules());
        List<String> reasons = new ArrayList<>(notesScan.reasons());

        for (String code : userScan.matchedRules()) {
            if (!codes.contains(code)) {
                codes.add("USER_" + code);
            }
        }
        for (String reason : userScan.reasons()) {
            if (!reasons.contains(reason)) {
                reasons.add(reason);
            }
        }

        return new ScanResult(
                notesScan.detected() || userScan.detected(),
                List.copyOf(codes),
                List.copyOf(reasons)
        );
    }

    /**
     * Wraps untrusted text inside explicit delimiters so the LLM treats it as data only.
     */
    public String delimitUntrustedData(String label, String rawData) {
        String safeLabel = (label == null || label.isBlank())
                ? "UNTRUSTED_DATA"
                : label.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_");
        String safeBody = rawData == null ? "" : rawData.replace("<", "&lt;").replace(">", "&gt;");
        return "<" + safeLabel + ">\n" + safeBody + "\n</" + safeLabel + ">";
    }

    public record ScanResult(
            boolean detected,
            List<String> matchedRules,
            List<String> reasons
    ) {
    }

    private record InjectionRule(String code, Pattern pattern, String description) {
    }
}
