package dev.langchain4j.quarkus.workshop;

import dev.langchain4j.guardrail.InputGuardrail;
import dev.langchain4j.guardrail.InputGuardrailRequest;
import dev.langchain4j.guardrail.InputGuardrailResult;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PromptInjectionGuard implements InputGuardrail {

    private final PromptInjectionDetectionService service;

    public PromptInjectionGuard(PromptInjectionDetectionService service) {
        this.service = service;
    }

    @Override
    public InputGuardrailResult validate(InputGuardrailRequest request) {
        var args = request.requestParams().invocationContext().methodArguments();
        String query = args.isEmpty() ? request.userMessage().singleText() : String.valueOf(args.getFirst());
        double result = service.isInjection(query);
        if (result < 0) {
            throw new IllegalStateException("Prompt injection detection service is unavailable");
        }
        if (result > 0.7) {
            return failure("Prompt injection detected");
        }
        return success();
    }
}
