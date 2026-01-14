package com.example.demo.model;

import lombok.Data;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class Truck {
    private String id;
    private int maxWeightLbs;
    private int maxVolumeCuft;
}

