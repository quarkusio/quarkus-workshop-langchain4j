package com.carmanagement.resource;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.jboss.resteasy.reactive.RestQuery;

import io.quarkus.logging.Log;

import com.carmanagement.service.CarManagementService;

@Path("/car-management")
public class CarManagementResource {

    @Inject
    CarManagementService carManagementService;

    @POST
    @Path("/return/{carNumber}")
    public Response processReturn(Integer carNumber, @RestQuery String feedback) {

        carManagementService.processCarReturn(carNumber, feedback != null ? feedback : "")
            .subscribe().with(
                result -> Log.infof("Car %d return completed: %s", carNumber, result),
                error  -> Log.errorf(error, "Car %d return failed", carNumber)
            );

        return Response.accepted().build();
    }

    @GET
    @Path("/report")
    @Produces(MediaType.TEXT_HTML)
    public Response report() {
        return Response.ok(carManagementService.report()).build();
    }
}
