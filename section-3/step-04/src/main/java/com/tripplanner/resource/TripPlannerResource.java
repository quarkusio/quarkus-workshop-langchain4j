package com.tripplanner.resource;

import com.tripplanner.agentic.workflow.TripPlannerSystem;
import com.tripplanner.model.TripPlan;
import com.tripplanner.model.TripRequest;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/trip")
@Produces(MediaType.APPLICATION_JSON)
public class TripPlannerResource {

    record ErrorResponse(String error, String message) {}

    @Inject
    TripPlannerSystem tripPlannerSystem;

    @POST
    @Path("/plan")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response planTrip(TripRequest request) {
        Response invalid = validatePlanRequest(request);
        if (invalid != null) return invalid;
        TripPlan plan = tripPlannerSystem.planTrip(
                request.destination(),
                request.startDate(),
                String.valueOf(request.days()),
                request.tripType(),
                String.valueOf(request.travelers()),
                request.budget(),
                request.preferences()
        );
        return Response.ok(plan).build();
    }

    private Response validatePlanRequest(TripRequest request) {
        if (request == null)
            return bad("Trip details are required.");
        if (request.destination() == null || request.destination().isBlank())
            return bad("Destination is required.");
        if (request.days() < 1 || request.days() > 30)
            return bad("Duration must be between 1 and 30 days.");
        return null;
    }

    private static Response bad(String message) {
        return Response.status(400).entity(new ErrorResponse("invalid_request", message)).build();
    }
}
