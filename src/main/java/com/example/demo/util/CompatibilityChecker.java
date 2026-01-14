package com.example.demo.util;

import com.example.demo.model.Order;

public class CompatibilityChecker {

    public static boolean isRouteCompatible(Order o, Order base) {
        return o.getOrigin().equals(base.getOrigin())
                && o.getDestination().equals(base.getDestination());
    }

    public static boolean isTimeCompatible(Order o1, Order o2) {
        return !o1.getPickupDate().isAfter(o2.getDeliveryDate())
                && !o2.getPickupDate().isAfter(o1.getDeliveryDate());
    }

}

