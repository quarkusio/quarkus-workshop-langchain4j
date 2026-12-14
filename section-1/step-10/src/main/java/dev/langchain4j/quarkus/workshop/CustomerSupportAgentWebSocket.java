package dev.langchain4j.quarkus.workshop;

import java.time.Duration;

import dev.langchain4j.guardrail.InputGuardrailException;
import io.quarkus.logging.Log;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.smallrye.mutiny.Multi;

@WebSocket(path = "/customer-support-agent")
public class CustomerSupportAgentWebSocket {

    private static final String FALLBACK_RESPONSE =
            "Failed to get a response from the AI Model. Are you sure it's up and running, and configured correctly?";

    private final CustomerSupportAgent customerSupportAgent;

    public CustomerSupportAgentWebSocket(CustomerSupportAgent customerSupportAgent) {
        this.customerSupportAgent = customerSupportAgent;
    }

    @OnOpen
    public String onOpen() {
        return "Welcome to Miles of Smiles! How can I help you today?";
    }

    @OnTextMessage
    public Multi<String> onTextMessage(String message) {
        return customerSupportAgent.chat(message)
                .ifNoItem().after(Duration.ofSeconds(15)).fail()
                .onFailure(e -> !(e instanceof InputGuardrailException))
                .retry().withBackOff(Duration.ofMillis(100)).atMost(3)
                .onFailure(e -> e instanceof InputGuardrailException && !(e.getCause() instanceof IllegalStateException))
                .recoverWithItem(e -> {
                    Log.errorf(e, "Error calling the LLM: %s", e.getMessage());
                    return "Sorry, I am unable to process your request at the moment. It's not something I'm allowed to do.";
                })
                .onFailure().recoverWithItem(e -> {
                    Log.errorf(e, "Error calling the LLM: %s", e.getMessage());
                    return FALLBACK_RESPONSE;
                });
    }
}
