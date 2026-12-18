package com.vehiclecare360.jobcard;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class JobStatusTest {

    @Test
    void validAndInvalidTransitionsAreEnforced() {
        assertThat(JobStatus.VEHICLE_RECEIVED.canTransitionTo(JobStatus.INSPECTION_PENDING)).isTrue();
        assertThat(JobStatus.VEHICLE_RECEIVED.canTransitionTo(JobStatus.DELIVERED)).isFalse();
        assertThat(JobStatus.READY_FOR_DELIVERY.canTransitionTo(JobStatus.DELIVERED)).isTrue();
        assertThat(JobStatus.DELIVERED.canTransitionTo(JobStatus.REPAIR_IN_PROGRESS)).isFalse();
    }
}
