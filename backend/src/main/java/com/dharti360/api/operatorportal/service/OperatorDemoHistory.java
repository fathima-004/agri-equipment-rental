package com.dharti360.api.operatorportal.service;

import com.dharti360.api.operator.model.Operator;
import com.dharti360.api.operatorportal.model.OperatorJob;
import com.dharti360.api.operatorportal.repository.OperatorJobRepository;
import com.dharti360.api.tempdata.repository.TempFarmerRepository;
import com.dharti360.api.tempdata.repository.TempMachineRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;

/**
 * DEMO ONLY (dharti.temp.seed=true): when an operator with no past jobs opens the app, give them three weeks of finished
 * jobs so the earnings page has something to show. Never runs when the temp demo data is switched off.
 */
@Component
public class OperatorDemoHistory {
    private static final String[][] FIELDS = {
            {"1001", "Khasra 214, north of the canal bridge"}, {"1002", "Behind the Sanwer mandi, plot 7"},
            {"1003", "Survey no. 88, next to the tube well"}, {"1004", "Mhow road, 2nd field after the temple"},
            {"1005", "Rampur, east of the school"}};
    private final OperatorJobRepository jobs;
    private final TempFarmerRepository farmers;
    private final TempMachineRepository machines;
    private final boolean enabled;

    public OperatorDemoHistory(OperatorJobRepository jobs, TempFarmerRepository farmers, TempMachineRepository machines,
                               @Value("${dharti.temp.seed:true}") boolean enabled) {
        this.jobs = jobs; this.farmers = farmers; this.machines = machines; this.enabled = enabled;
    }

    @Transactional
    public void ensure(Operator op) {
        if (!enabled || jobs.existsByOperatorIdAndWorkDayBefore(op.getProfileId(), OperatorRoster.today())) return;
        boolean tractor = op.equipmentView().contains("TRACTOR"), harvester = op.equipmentView().contains("HARVESTER");
        if (!tractor && !harvester) return;
        LocalDate today = OperatorRoster.today();
        int[] daysAgo = {21, 18, 16, 13, 11, 8, 6, 3, 2};
        for (int i = 0; i < daysAgo.length; i++) {
            String type = harvester && (!tractor || i % 3 == 0) ? "Harvester" : "Tractor";
            String unit = type.equals("Harvester") ? "H" + (1 + i % 2) : "T" + (3 + i % 4);
            String[] field = FIELDS[i % FIELDS.length];
            if (!machines.existsById(unit) || !farmers.existsById(field[0])) return;
            LocalDate day = today.minusDays(daysAgo[i]);
            LocalTime start = LocalTime.of(i % 2 == 0 ? 7 : 9, 0);
            int hours = i % 3 == 0 ? 6 : 4;
            String village = farmers.findById(field[0]).map(f -> f.getVillage()).orElse(null);
            OperatorJob job = new OperatorJob(op.getProfileId(), null, unit, field[0], day, start, start.plusHours(hours),
                    village, field[1], OperatorRoster.task(type), hours * OperatorRoster.ratePaisePerHour(type));
            Instant began = day.atTime(start).atZone(OperatorRoster.IST).toInstant();
            jobs.save(job.completed(began, began.plus(Duration.ofHours(hours)), daysAgo[i] > 7));
        }
    }
}
