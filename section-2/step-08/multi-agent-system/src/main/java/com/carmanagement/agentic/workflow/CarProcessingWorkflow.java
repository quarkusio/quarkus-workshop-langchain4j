package com.carmanagement.agentic.workflow;

import com.carmanagement.agentic.agents.CarConditionFeedbackAgent;
import com.carmanagement.agentic.agents.CarImageAnalysisAgent;
import com.carmanagement.agentic.agents.FleetSupervisorAgent;
import com.carmanagement.model.CarConditions;
import com.carmanagement.model.CarInfo;
import com.carmanagement.model.FeedbackTask;
import dev.langchain4j.agentic.agent.ErrorContext;
import dev.langchain4j.agentic.agent.ErrorRecoveryResult;
import dev.langchain4j.agentic.agent.MissingArgumentException;
import dev.langchain4j.agentic.declarative.ErrorHandler;
import dev.langchain4j.agentic.declarative.Output;
import dev.langchain4j.agentic.declarative.SequenceAgent;
import dev.langchain4j.agentic.observability.MonitoredAgent;
import dev.langchain4j.data.message.ImageContent;
import io.quarkus.logging.Log;

import java.util.List;

public interface CarProcessingWorkflow extends MonitoredAgent {

    // --8<-- [start:sequence-agent]
    @SequenceAgent(outputKey = "carProcessingAgentResult",
            subAgents = { CarImageAnalysisAgent.class, FeedbackAnalysisWorkflow.class, FleetSupervisorAgent.class, CarConditionFeedbackAgent.class })
    // --8<-- [end:sequence-agent]
    CarConditions processCarReturn(
            List<FeedbackTask> tasks,
            CarInfo carInfo,
            Integer carNumber,
            String feedback,
            ImageContent carImage);

    @Output
    static CarConditions output(CarConditions carConditions) {
        return carConditions;
    }

    // --8<-- [start:error-handler]
    @ErrorHandler
    static ErrorRecoveryResult errorHandler(ErrorContext errorContext) {
        if (errorContext.agentName().equals("estimateValue")) {
            Log.warn("Pricing agent unavailable, continuing with a fallback value");
            return ErrorRecoveryResult.result("Estimated Value: unknown (pricing service unavailable)");
        }
        if (errorContext.agentName().equals("analyzeForCondition")
                && errorContext.exception() instanceof MissingArgumentException mEx
                && mEx.argumentName().equals("approvalDecision")) {
            Log.warn("No human approval decision, continuing with an empty one");
            errorContext.agenticScope().writeState("approvalDecision", "");
            return ErrorRecoveryResult.retry();
        }
        return ErrorRecoveryResult.throwException();
    }
    // --8<-- [end:error-handler]
}
