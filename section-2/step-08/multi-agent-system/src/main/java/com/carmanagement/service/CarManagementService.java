package com.carmanagement.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import com.carmanagement.agentic.workflow.CarProcessingWorkflow;
import com.carmanagement.model.CarConditions;
import com.carmanagement.model.CarInfo;
import com.carmanagement.model.CarStatus;
import com.carmanagement.model.FeedbackTask;
import dev.langchain4j.data.message.ImageContent;
import io.quarkus.logging.Log;
import io.smallrye.mutiny.Uni;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static dev.langchain4j.agentic.observability.HtmlReportGenerator.generateReport;

@ApplicationScoped
public class CarManagementService {

    @Inject
    CarProcessingWorkflow carProcessingWorkflow;

    private final Set<Integer> activeRuns = ConcurrentHashMap.newKeySet();

    public Uni<String> processCarReturn(Integer carNumber, String feedback, ImageContent carImage) {

        return Uni.createFrom().item(() -> {
            if (!activeRuns.add(carNumber)) {
                Log.warnf("Car %d is already being processed, ignoring duplicate submission", carNumber);
                return "Car " + carNumber + " is already being processed";
            }
            CarInfo carInfo = findCarInfo(carNumber);
            if (carInfo == null) {
                activeRuns.remove(carNumber);
                return "Car not found with number: " + carNumber;
            }
            if (carInfo.status == CarStatus.PROCESSING) {
                activeRuns.remove(carNumber);
                Log.warnf("Car %d status is already PROCESSING in DB, ignoring duplicate submission", carNumber);
                return "Car " + carNumber + " is already being processed";
            }
            CarStatus previousStatus = carInfo.status;
            markCarProcessing(carNumber);

            try {
                List<FeedbackTask> tasks = List.of(
                        FeedbackTask.cleaning(),
                        FeedbackTask.maintenance(),
                        FeedbackTask.disposition()
                );

                CarConditions carConditions = carProcessingWorkflow.processCarReturn(
                        tasks,
                        carInfo,
                        carNumber,
                        feedback,
                        carImage);

                carInfo.condition = carConditions.generalCondition();

                switch (carConditions.carAssignment()) {
                    case DISPOSITION:
                        carInfo.status = CarStatus.PENDING_DISPOSITION;
                        Log.info("Car marked for disposition - awaiting final decision");
                        break;
                    case MAINTENANCE:
                        carInfo.status = CarStatus.IN_MAINTENANCE;
                        break;
                    case CLEANING:
                        carInfo.status = CarStatus.AT_CLEANING;
                        break;
                    case NONE:
                        carInfo.status = CarStatus.AVAILABLE;
                        break;
                }

                updateCarInfo(carInfo);

                return carConditions.generalCondition();
            } catch (RuntimeException e) {
                restoreCarStatus(carNumber, previousStatus);
                throw e;
            }
        })
        .eventually(() -> activeRuns.remove(carNumber))
        .runSubscriptionOn(io.smallrye.mutiny.infrastructure.Infrastructure.getDefaultWorkerPool());
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    CarInfo findCarInfo(Integer carNumber) {
        return CarInfo.findById(carNumber);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    void markCarProcessing(Integer carNumber) {
        CarInfo car = CarInfo.findById(carNumber);
        if (car != null) {
            car.status = CarStatus.PROCESSING;
            CarInfo.getEntityManager().merge(car);
        }
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    void restoreCarStatus(Integer carNumber, CarStatus status) {
        CarInfo car = CarInfo.findById(carNumber);
        if (car != null) {
            car.status = status;
            CarInfo.getEntityManager().merge(car);
        }
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    void updateCarInfo(CarInfo carInfo) {
        CarInfo.getEntityManager().merge(carInfo);
    }

    public String report() {
        return generateReport(carProcessingWorkflow.agentMonitor());
    }
}
