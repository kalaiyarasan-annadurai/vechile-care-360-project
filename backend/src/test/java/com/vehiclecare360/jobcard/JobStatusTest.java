package com.vehiclecare360.jobcard;

import com.vehiclecare360.vehicle.Vehicle;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class JobStatusTest {

    @Test
    void simplifiedTransitionsAndClosedStatesWork() {
        assertThat(JobStatus.VEHICLE_RECEIVED.canTransitionTo(JobStatus.REPAIR_IN_PROGRESS)).isTrue();
        assertThat(JobStatus.VEHICLE_RECEIVED.canTransitionTo(JobStatus.READY_FOR_DELIVERY)).isTrue();
        assertThat(JobStatus.VEHICLE_RECEIVED.canTransitionTo(JobStatus.DELIVERED)).isTrue();
        assertThat(JobStatus.READY_FOR_DELIVERY.canTransitionTo(JobStatus.DELIVERED)).isTrue();
        assertThat(JobStatus.DELIVERED.canTransitionTo(JobStatus.REPAIR_IN_PROGRESS)).isFalse();
        assertThat(JobStatus.DELIVERED.isClosed()).isTrue();
        assertThat(JobStatus.CANCELLED.isClosed()).isTrue();
        assertThat(JobStatus.REPAIR_IN_PROGRESS.isClosed()).isFalse();
    }

    @Test
    void formatsIndianRegistrationNumbersWithUppercaseAndSpaces() {
        assertThat(Vehicle.formatRegNo("Tn11bs4050")).isEqualTo("TN 11 BS 4050");
        assertThat(Vehicle.formatRegNo("TN70D5313")).isEqualTo("TN 70 D 5313");
        assertThat(Vehicle.formatRegNo("tn 70-d-5313")).isEqualTo("TN 70 D 5313");
        assertThat(Vehicle.formatRegNo("22bh1234aa")).isEqualTo("22 BH 1234 AA");
        assertThat(Vehicle.formatRegNo("   ")).isNull();
    }
}
