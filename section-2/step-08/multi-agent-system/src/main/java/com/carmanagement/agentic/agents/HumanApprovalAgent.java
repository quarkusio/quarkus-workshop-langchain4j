package com.carmanagement.agentic.agents;

import com.carmanagement.model.ApprovalProposal;
import com.carmanagement.service.ApprovalService;
import dev.langchain4j.agentic.declarative.HumanInTheLoop;
import io.quarkiverse.langchain4j.agentic.runtime.CdiBean;
import io.quarkus.logging.Log;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public interface HumanApprovalAgent {

    @HumanInTheLoop(outputKey = "approvalDecision", description = "Coordinates human approval for high-value vehicle dispositions using the requestHumanApproval tool")
    static String reviewDispositionProposal(
            String carMake,
            String carModel,
            Integer carYear,
            Integer carNumber,
            String carValue,
            String dispositionProposal,
            String dispositionReason,
            String carCondition,
            String feedback,
            @CdiBean ApprovalService approvalService
    ) {

        Log.infof("HITL Tool: Creating approval proposal for car %d - %s %s %s",
                carNumber, carYear, carMake, carModel);
        Log.info("WORKFLOW PAUSED - Waiting for human approval decision via UI");

        try {
            CompletableFuture<ApprovalProposal> approvalFuture =
                    approvalService.createProposalAndWaitForDecision(
                            carNumber, carMake, carModel, carYear, carValue,
                            dispositionProposal, dispositionReason, carCondition, feedback
                    );

            ApprovalProposal result = approvalFuture.get(5, TimeUnit.MINUTES);

            Log.infof("WORKFLOW RESUMED - Human decision received: %s", result.decision);

            String finalDecision;
            if ("KEEP_CAR".equals(result.decision)) {
                finalDecision = "KEEP_CAR";
            } else if ("DISPOSE_CAR".equals(result.decision)) {
                finalDecision = "DISPOSE_CAR";
            } else {
                Log.warnf("Unexpected decision '%s' for car %d, keeping the car", result.decision, carNumber);
                finalDecision = "KEEP_CAR";
            }

            return String.format("""
                Human final decision: %s
                Reason: %s
                Approved By: %s
                Decision Time: %s
                """,
                    finalDecision,
                    result.approvalReason != null ? result.approvalReason : "No reason provided",
                    result.approvedBy != null ? result.approvedBy : "Unknown",
                    result.decidedAt != null ? result.decidedAt.toString() : "Unknown"
            );

        } catch (TimeoutException e) {
            Log.error("TIMEOUT: No human decision received within 5 minutes, defaulting to KEEP_CAR");
            expire(approvalService, carNumber,
                    "Timeout - no decision within 5 minutes, keeping the car in maintenance");
            return "Human final decision: KEEP_CAR\nReason: Timeout - no decision within 5 minutes, keeping the car in maintenance.\n";
        } catch (Exception e) {
            Log.errorf(e, "ERROR: Failed to get human approval for car %d", carNumber);
            expire(approvalService, carNumber, "Error waiting for approval: " + e.getMessage());
            return String.format(
                "Human final decision: KEEP_CAR\nReason: Error waiting for approval: %s\n", e.getMessage());
        }
    }

    private static void expire(ApprovalService approvalService, Integer carNumber, String reason) {
        try {
            approvalService.expirePendingProposal(carNumber, reason);
        } catch (RuntimeException e) {
            Log.errorf(e, "Failed to expire the approval proposal of car %d", carNumber);
        }
    }
}
