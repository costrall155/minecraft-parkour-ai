package com.parkourai;

import com.parkourai.core.model.*;
import com.parkourai.core.sense.TargetSelector;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class TargetSelectorTest {
    @Test void selectsReachableSurfaceAhead() {
        WorldSnapshot world = new WorldSnapshot(List.of(new Surface(0,0,0), new Surface(0,0,2), new Surface(7,0,0)), 1);
        var selected = new TargetSelector().select(world,0.5,0,0.5,0,"0:0:0");
        assertThat(selected).isPresent();
        assertThat(selected.orElseThrow().surface().z()).isEqualTo(2);
    }
}
