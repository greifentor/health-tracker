package de.ollie.healthtracker.gui.swing.chart.weight;

import de.ollie.healthtracker.core.service.WeightMeasurementHistoryService;
import jakarta.inject.Named;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;

/**
 * Builds the {@link WeightChartData} for the weight chart from the measurement history: one data point per day of the
 * window, holding the average weight of that day and the body mass index derived from it using the configured body
 * height ({@code chart.weight.body-height-meters}).
 */
@Named
public class WeightChartDataProvider {

	private final WeightMeasurementHistoryService weightMeasurementHistoryService;
	private final double bodyHeightMeters;

	public WeightChartDataProvider(
		WeightMeasurementHistoryService weightMeasurementHistoryService,
		@Value("${chart.weight.body-height-meters:0}") double bodyHeightMeters
	) {
		this.weightMeasurementHistoryService = weightMeasurementHistoryService;
		this.bodyHeightMeters = bodyHeightMeters;
	}

	/** Builds the chart data for the last {@code windowDays} days (ending today): the daily average weight in kg. */
	public List<WeightChartData> create(int windowDays) {
		LocalDate today = LocalDate.now();
		// Average the weight per day over the window. Index: [kgSum, count].
		Map<LocalDate, double[]> perDay = new HashMap<>();
		weightMeasurementHistoryService
			.findAllOfLastDays(windowDays - 1)
			.forEach(wm -> {
				if (wm.getKg() == null) {
					return;
				}
				double[] sums = perDay.computeIfAbsent(wm.getDateOfRecording(), d -> new double[2]);
				sums[0] += wm.getKg().doubleValue();
				sums[1]++;
			});
		List<WeightChartData> result = new ArrayList<>();
		perDay.forEach((date, sums) -> {
			double averageKg = sums[0] / sums[1];
			result.add(new WeightChartData(windowPosition(date, today, windowDays), averageKg, bodyMassIndex(averageKg)));
		});
		return result;
	}

	private double bodyMassIndex(double kg) {
		if (bodyHeightMeters <= 0) {
			return 0;
		}
		return kg / (bodyHeightMeters * bodyHeightMeters);
	}

	/** Maps a date to its 1-based position within the {@code windowDays}-day window ending today (today = last). */
	private int windowPosition(LocalDate date, LocalDate today, int windowDays) {
		return windowDays - (int) (today.toEpochDay() - date.toEpochDay());
	}
}
