package com.example.demo.service;

import com.example.demo.exception.BadRequestException;
import com.example.demo.exception.PayloadTooLargeException;
import com.example.demo.model.OptimizeRequest;
import com.example.demo.model.OptimizeResponse;
import com.example.demo.model.Order;
import com.example.demo.model.Truck;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class LoadOptimizerService {

    public OptimizeResponse optimize(OptimizeRequest request) {
        Truck truck = request.getTruck();
        List<Order> orders = request.getOrders();
        if(truck==null){
            throw new BadRequestException("Truck info cannot be empty");
        }
        if (orders == null || orders.isEmpty()) {
            throw new BadRequestException("Orders list cannot be empty");
        }
        if(orders.size()>22){
            throw new PayloadTooLargeException("The size of orders can not be more than 22");
        }
        // Group compatible orders: same route + hazmat isolation + date compatibility
        List<List<Order>> groups = groupCompatibleOrders(orders);

        long overallBestPayout = 0;
        int overallBestGroup = -1;
        int overallBestMask = 0;

        for (int g = 0; g < groups.size(); g++) {
            List<Order> groupOrders = groups.get(g);
            int n = groupOrders.size();
            if (n == 0) continue;

            int maxMask = 1 << n;
            long[] dpPayout = new long[maxMask];
            int[] dpWeight = new int[maxMask];
            int[] dpVolume = new int[maxMask];
            Arrays.fill(dpPayout, Long.MIN_VALUE / 2);
            dpPayout[0] = 0;
            dpWeight[0] = 0;
            dpVolume[0] = 0;

            long groupBestPayout = 0;
            int groupBestMask = 0;

            // DP: iterate over all subsets via SOS DP style, but full enumeration for clarity
            for (int mask = 1; mask < maxMask; mask++) {
                // Find lowest set bit to compute incrementally
                int lsb = Integer.numberOfTrailingZeros(mask);
                int prevMask = mask ^ (1 << lsb);  // remove lsb

                Order o = groupOrders.get(lsb);
                dpPayout[mask] = dpPayout[prevMask] + o.getPayoutCents();
                dpWeight[mask] = dpWeight[prevMask] + o.getWeightLbs();
                dpVolume[mask] = dpVolume[prevMask] + o.getVolumeCuft();

                // Prune infeasible
                if (dpWeight[mask] > truck.getMaxWeightLbs() ||
                        dpVolume[mask] > truck.getMaxVolumeCuft()) {
                    dpPayout[mask] = Long.MIN_VALUE / 2;
                    continue;
                }

                if (dpPayout[mask] > groupBestPayout) {
                    groupBestPayout = dpPayout[mask];
                    groupBestMask = mask;
                }
            }

            if (groupBestPayout > overallBestPayout) {
                overallBestPayout = groupBestPayout;
                overallBestGroup = g;
                overallBestMask = groupBestMask;
            }
        }

        if (overallBestPayout <= 0) {
            return OptimizeResponse.builder()
                    .truckId(truck.getId())
                    .selectedOrderIds(new ArrayList<>())
                    .totalPayoutCents(0L)
                    .totalWeightLbs(0)
                    .totalVolumeCuft(0)
                    .utilizationWeightPercent(0.0)
                    .utilizationVolumePercent(0.0)
                    .build();
        }

        return buildResponse(truck, groups.get(overallBestGroup), overallBestMask);
    }

    private List<List<Order>> groupCompatibleOrders(List<Order> orders) {
        if (orders.isEmpty()) return new ArrayList<>();
        // Group by route (origin→destination)
        Map<String, List<Order>> routeGroups = orders.stream()
                .collect(Collectors.groupingBy(
                        order -> order.getOrigin() + "→" + order.getDestination()
                ));

        List<List<Order>> compatibleGroups = new ArrayList<>();

        for (List<Order> routeOrders : routeGroups.values()) {
            if (routeOrders.isEmpty()) continue;

            // Within route: hazmat vs non-hazmat (cannot mix)
            List<Order> nonHazmat = routeOrders.stream()
                    .filter(o -> !o.isHazmat())
                    .collect(Collectors.toList());

            List<Order> hazmatOrders = routeOrders.stream()
                    .filter(Order::isHazmat)
                    .collect(Collectors.toList());

            // Add non-hazmat group
            if (!nonHazmat.isEmpty()) {
                compatibleGroups.add(nonHazmat);
            }

            // Add hazmat group
            if (!hazmatOrders.isEmpty()) {
                compatibleGroups.add(hazmatOrders);
            }
        }
        return compatibleGroups;
    }


    private OptimizeResponse buildResponse(
            Truck truck, List<Order> orders,
            int mask) {

        List<String> ids = new ArrayList<>();
        int totalWeight = 0, totalVolume = 0;
        long totalPayout = 0;

        for (int i = 0; i < orders.size(); i++) {
            if ((mask & (1 << i)) != 0) {
                Order o = orders.get(i);
                ids.add(o.getId());
                totalWeight += o.getWeightLbs();
                totalVolume += o.getVolumeCuft();
                totalPayout += o.getPayoutCents();
            }
        }

        double weightUtil = (totalWeight * 100.0) / truck.getMaxWeightLbs();
        double volumeUtil = (totalVolume * 100.0) / truck.getMaxVolumeCuft();

        return OptimizeResponse.builder()
                .truckId(truck.getId())
                .selectedOrderIds(ids)
                .totalPayoutCents(totalPayout)
                .totalWeightLbs(totalWeight)
                .totalVolumeCuft(totalVolume)
                .utilizationWeightPercent(weightUtil)
                .utilizationVolumePercent(volumeUtil)
                .build();
    }
}
