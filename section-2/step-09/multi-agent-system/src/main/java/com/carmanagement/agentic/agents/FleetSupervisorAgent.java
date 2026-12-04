package com.carmanagement.agentic.agents;

import com.carmanagement.model.CarInfo;
import com.carmanagement.model.FeedbackAnalysisResults;
import dev.langchain4j.agentic.declarative.SupervisorAgent;
import dev.langchain4j.agentic.declarative.SupervisorRequest;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Locale;

public class FleetSupervisorAgent {

    @ConfigProperty(name = "car-management.approval.threshold")
    int approvalThreshold;

    @SupervisorAgent(
        outputKey = "supervisorDecision",
        subAgents = {
            PricingAgent.class,
            DispositionProposalAgent.class,
            HumanApprovalAgent.class,
            DispositionAgent.class,
            MaintenanceAgent.class,
            CleaningAgent.class
        }
    )
    public native String superviseCarProcessing(
        CarInfo carInfo,
        Integer carNumber,
        String feedback,
        FeedbackAnalysisResults feedbackAnalysisResults
    );

    @SupervisorRequest()
    String request(
        CarInfo carInfo,
        Integer carNumber,
        String feedback,
        FeedbackAnalysisResults feedbackAnalysisResults
    ) {
        String threshold = String.format(Locale.US, "$%,d", approvalThreshold);

        boolean dispositionRequired = feedbackAnalysisResults.dispositionAnalysis() != null &&
                                     feedbackAnalysisResults.dispositionAnalysis().toUpperCase().contains("DISPOSITION_REQUIRED");
        
        String noDispositionMessage = """
            Disposition is not required. 
            Proceed with normal maintenance and cleaning workflow. 
            If cleaning or maintenance is required, invoke the appropriate agents.
                """;

        String dispositionMessage = """
           DISPOSITION_REQUIRED
           
           Follow these steps EXACTLY in order — do not skip any step:
           
           STEP 1: Call PricingAgent once to get the market value. Keep the exact $ format it returns.
                   If unavailable, assume HIGH-VALUE.
           
           STEP 2A (HIGH-VALUE path — value > %s):
              2a. Call DispositionProposalAgent once. Its output is ONLY A PROPOSAL — it is NOT the final decision.
                  You have no authority to decide. You MUST wait for the human.
              2b. MANDATORY: Call HumanApprovalAgent once. This ALWAYS follows step 2a for HIGH-VALUE cars.
                  Do NOT skip this step regardless of what DispositionProposalAgent returned.
                  The workflow will pause until a human responds.
              2c. Read the HumanApprovalAgent result. It will say either:
                  "Human final decision: KEEP_CAR" or "Human final decision: DISPOSE_CAR".
                  Do NOT use DispositionProposalAgent output to decide — only the human decision counts.
           
           STEP 2B (LOW-VALUE path — value <= %s):
              2a. Call DispositionAgent once.
              2b. KEEP in its output means final = KEEP_CAR. SCRAP/SELL/DONATE means final = DISPOSE_CAR.
           
           STEP 3:
              IF final = KEEP_CAR:
                 - Call MaintenanceAgent if maintenance is needed.
                 - Call CleaningAgent if cleaning is needed.
                 - Then call done.
              IF final = DISPOSE_CAR:
                 - Call done IMMEDIATELY. Do NOT call MaintenanceAgent or CleaningAgent.
           
           CRITICAL: Each agent must be called AT MOST ONCE. After calling done, stop.
           """.formatted(threshold, threshold);

        return """
            You are a fleet supervisor for a car rental company. You coordinate action agents based on feedback analysis.
            
            The feedback has already been analyzed and you have these inputs:
            - cleaningAnalysis: What cleaning is needed (or "CLEANING_NOT_REQUIRED")
            - maintenanceAnalysis: What maintenance is needed (or "MAINTENANCE_NOT_REQUIRED")
            - dispositionAnalysis: Whether severe damage requires disposition (or "DISPOSITION_NOT_REQUIRED")
            
            Your job is to invoke the appropriate ACTION agents for this car
            
            Car: """ + carInfo.year + " " + carInfo.make + " " + carInfo.model + " (#" + carNumber + ")" + """
            
            Current Condition: """ + carInfo.condition + """
            
            Feedback: """ + feedback + """
            
            Cleaning Analysis: """ + feedbackAnalysisResults.cleaningAnalysis() + """
            
            Maintenance Analysis: """ + feedbackAnalysisResults.maintenanceAnalysis() + """
            
            Disposition Analysis: """ + (dispositionRequired ? dispositionMessage : noDispositionMessage);
    }
}


