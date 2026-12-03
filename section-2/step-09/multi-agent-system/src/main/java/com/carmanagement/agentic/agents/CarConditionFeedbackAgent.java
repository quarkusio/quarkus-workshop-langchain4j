package com.carmanagement.agentic.agents;

import com.carmanagement.model.CarConditions;
import com.carmanagement.model.CarInfo;
import com.carmanagement.model.FeedbackAnalysisResults;
import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

public interface CarConditionFeedbackAgent {

    @SystemMessage("""
        Summarize car processing results as JSON. Do NOT re-evaluate the car's condition.
        
        Output format:
        {
          "generalCondition": "concise description (max 200 chars)",
          "carAssignment": "DISPOSITION|MAINTENANCE|CLEANING|NONE",
          "dispositionStatus": "DISPOSITION_APPROVED|DISPOSITION_NOT_REQUIRED",
          "dispositionReason": "reason or null"
        }
        
        Rules for carAssignment — apply the FIRST matching rule in order:
        1. If Human Decision contains "KEEP_CAR" → KEEP path:
           - disposition was required → MAINTENANCE (the car was kept despite severe damage and must be repaired before renting)
           - maintenance needed → MAINTENANCE
           - only cleaning needed → CLEANING
           - neither → NONE
        2. If Human Decision contains "DISPOSE_CAR" → DISPOSITION
        3. If Human Decision is absent, empty, or the literal text "null", fall back to Supervisor Decision:
           a. Contains "KEEP_CAR" anywhere → KEEP path (MAINTENANCE/CLEANING/NONE)
           b. Contains "DISPOSE_CAR" anywhere → DISPOSITION
           c. No KEEP/DISPOSE signal → use feedback: if disposition required → DISPOSITION, else MAINTENANCE/CLEANING/NONE
        
        dispositionStatus:
        - DISPOSITION carAssignment + Human Decision present → DISPOSITION_APPROVED
        - otherwise → DISPOSITION_NOT_REQUIRED
        
        generalCondition: one sentence summarising what was decided and why.
        """)
    @UserMessage("""
            Car: {carInfo.year} {carInfo.make} {carInfo.model} (#{carNumber})
            
            Human Decision (authoritative — takes priority over everything else): {approvalDecision}
            
            Supervisor Decision: {supervisorDecision}
            
            Feedback Analysis Results:
            - Disposition: {feedbackAnalysisResults.dispositionAnalysis}
            - Maintenance: {feedbackAnalysisResults.maintenanceAnalysis}
            - Cleaning: {feedbackAnalysisResults.cleaningAnalysis}
            """)
    @Agent(description = "Final car condition analyzer. Determines the car's condition, assignment, and approval status based on all feedback.",
            outputKey = "carConditions")
    CarConditions analyzeForCondition(
            CarInfo carInfo,
            Integer carNumber,
            FeedbackAnalysisResults feedbackAnalysisResults,
            String supervisorDecision,
            String approvalDecision);
}
