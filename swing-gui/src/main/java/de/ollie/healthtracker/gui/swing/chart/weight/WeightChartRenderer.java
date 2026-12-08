package de.ollie.healthtracker.gui.swing.chart.weight;

import static de.ollie.healthtracker.gui.swing.Constants.HGAP;

import de.ollie.healthtracker.gui.swing.chart.TrendLine;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Stroke;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Draws the weight chart onto a {@link Graphics2D}: the value grid (y-axis, configurable kg range), the day grid
 * (x-axis), the axes, the weight line with markers and the legend. Holds no mutable state, so a single instance can be
 * reused for every repaint.
 */
class WeightChartRenderer {

	private static final int PADDING_LEFT = 48;
	private static final int PADDING_RIGHT = 52;
	private static final int PADDING_TOP = 20;
	private static final int PADDING_BOTTOM = 44;
	private static final int LEGEND_HEIGHT = 24;
	private static final int MARKER_RADIUS = 3;
	private static final int LABEL_GAP = 2;
	private static final int DAY_LABEL_STEP = 5;
	private static final int TARGET_VALUE_GRID_LINES = 6;

	private static final Color COLOR_AXIS = Color.DARK_GRAY;
	private static final Color COLOR_GRID = new Color(0xE0E0E0);
	private static final Color COLOR_WEIGHT = new Color(0x2980B9);
	private static final Color COLOR_BMI = new Color(0xE67E22);
	private static final Color COLOR_BMI_NORMAL_LINE = new Color(0x27AE60);
	private static final Color COLOR_BMI_NORMAL_BAND = new Color(39, 174, 96, 28);
	private static final Stroke SERIES_STROKE = new BasicStroke(2f);
	private static final Stroke BOUND_STROKE = new BasicStroke(
		1f,
		BasicStroke.CAP_BUTT,
		BasicStroke.JOIN_MITER,
		1f,
		new float[] { 4f, 3f },
		0f
	);
	private static final Stroke TREND_STROKE = new BasicStroke(
		1.5f,
		BasicStroke.CAP_BUTT,
		BasicStroke.JOIN_MITER,
		1f,
		new float[] { 2f, 3f },
		0f
	);

	void render(
		Graphics2D g2,
		int width,
		int height,
		List<WeightChartData> data,
		int days,
		LocalDate windowEndDate,
		double minWeight,
		double maxWeight,
		double bmiNormalLowerBound,
		double bmiNormalUpperBound
	) {
		int plotLeft = PADDING_LEFT;
		int plotRight = width - PADDING_RIGHT;
		int plotTop = PADDING_TOP;
		int plotBottom = height - PADDING_BOTTOM - LEGEND_HEIGHT;
		if (plotRight <= plotLeft || plotBottom <= plotTop || maxWeight <= minWeight) {
			return;
		}
		drawValueGridAndLabels(g2, plotLeft, plotRight, plotTop, plotBottom, minWeight, maxWeight);
		drawDayGridAndLabels(g2, plotLeft, plotRight, plotTop, plotBottom, days, windowEndDate);
		g2.setColor(COLOR_AXIS);
		g2.drawLine(plotLeft, plotTop, plotLeft, plotBottom);
		g2.drawLine(plotLeft, plotBottom, plotRight, plotBottom);
		drawWeightLine(g2, plotLeft, plotRight, plotTop, plotBottom, data, days, minWeight, maxWeight);
		drawTrend(g2, plotLeft, plotRight, plotTop, plotBottom, data, days, minWeight, maxWeight);
		boolean bmiPresent = hasBmi(data);
		boolean normalRangePresent = false;
		if (bmiPresent) {
			normalRangePresent =
				drawBmiAxisAndLine(
					g2,
					plotLeft,
					plotRight,
					plotTop,
					plotBottom,
					data,
					days,
					bmiNormalLowerBound,
					bmiNormalUpperBound
				);
		}
		drawLegend(g2, plotLeft, height - LEGEND_HEIGHT, bmiPresent, normalRangePresent);
	}

	private boolean hasBmi(List<WeightChartData> data) {
		return data.stream().anyMatch(entry -> entry.bmi() > 0);
	}

	private boolean drawBmiAxisAndLine(
		Graphics2D g2,
		int plotLeft,
		int plotRight,
		int plotTop,
		int plotBottom,
		List<WeightChartData> data,
		int days,
		double bmiNormalLowerBound,
		double bmiNormalUpperBound
	) {
		double[] range = bmiRange(data, bmiNormalLowerBound, bmiNormalUpperBound);
		double min = range[0];
		double max = range[1];
		double step = range[2];
		if (max <= min) {
			return false;
		}
		boolean normalRangePresent = drawBmiNormalRange(
			g2,
			plotLeft,
			plotRight,
			plotTop,
			plotBottom,
			min,
			max,
			bmiNormalLowerBound,
			bmiNormalUpperBound
		);
		FontMetrics fm = g2.getFontMetrics();
		g2.setColor(COLOR_AXIS);
		g2.drawLine(plotRight, plotTop, plotRight, plotBottom);
		for (double value = Math.ceil(min / step) * step; value <= max + 1e-9; value += step) {
			int y = yForWeight(value, plotTop, plotBottom, min, max);
			g2.setColor(COLOR_BMI);
			g2.drawString(formatValue(value), plotRight + HGAP, y + fm.getAscent() / 2 - 1);
		}
		List<Point> points = new ArrayList<>();
		for (WeightChartData entry : data) {
			if (entry.bmi() <= 0) {
				continue;
			}
			int x = xForDay(plotLeft, plotRight, entry.day(), days);
			int y = yForWeight(entry.bmi(), plotTop, plotBottom, min, max);
			points.add(new Point(x, y));
		}
		g2.setColor(COLOR_BMI);
		g2.setStroke(SERIES_STROKE);
		for (int i = 1; i < points.size(); i++) {
			Point from = points.get(i - 1);
			Point to = points.get(i);
			g2.drawLine(from.x, from.y, to.x, to.y);
		}
		for (Point point : points) {
			g2.fillOval(point.x - MARKER_RADIUS, point.y - MARKER_RADIUS, 2 * MARKER_RADIUS, 2 * MARKER_RADIUS);
		}
		return normalRangePresent;
	}

	private boolean drawBmiNormalRange(
		Graphics2D g2,
		int plotLeft,
		int plotRight,
		int plotTop,
		int plotBottom,
		double min,
		double max,
		double lowerBound,
		double upperBound
	) {
		boolean lowerVisible = isBoundVisible(lowerBound, min, max);
		boolean upperVisible = isBoundVisible(upperBound, min, max);
		if (!lowerVisible && !upperVisible) {
			return false;
		}
		if (lowerVisible && upperVisible && upperBound > lowerBound) {
			int yTop = yForWeight(upperBound, plotTop, plotBottom, min, max);
			int yBottom = yForWeight(lowerBound, plotTop, plotBottom, min, max);
			g2.setColor(COLOR_BMI_NORMAL_BAND);
			g2.fillRect(plotLeft, yTop, plotRight - plotLeft, yBottom - yTop);
		}
		g2.setStroke(BOUND_STROKE);
		g2.setColor(COLOR_BMI_NORMAL_LINE);
		if (lowerVisible) {
			drawBoundLine(g2, plotLeft, plotRight, yForWeight(lowerBound, plotTop, plotBottom, min, max));
		}
		if (upperVisible) {
			drawBoundLine(g2, plotLeft, plotRight, yForWeight(upperBound, plotTop, plotBottom, min, max));
		}
		return true;
	}

	private void drawBoundLine(Graphics2D g2, int plotLeft, int plotRight, int y) {
		g2.drawLine(plotLeft, y, plotRight, y);
	}

	private boolean isBoundVisible(double bound, double min, double max) {
		return bound > 0 && bound >= min && bound <= max;
	}

	private double[] bmiRange(List<WeightChartData> data, double lowerBound, double upperBound) {
		double min = Double.MAX_VALUE;
		double max = -Double.MAX_VALUE;
		if (lowerBound > 0) {
			min = Math.min(min, lowerBound);
			max = Math.max(max, lowerBound);
		}
		if (upperBound > 0) {
			min = Math.min(min, upperBound);
			max = Math.max(max, upperBound);
		}
		for (WeightChartData entry : data) {
			if (entry.bmi() <= 0) {
				continue;
			}
			min = Math.min(min, entry.bmi());
			max = Math.max(max, entry.bmi());
		}
		if (max <= min) {
			min = min - 1;
			max = max + 1;
		}
		double step = niceStep((max - min) / TARGET_VALUE_GRID_LINES);
		double axisMin = Math.floor(min / step) * step;
		double axisMax = Math.ceil(max / step) * step;
		return new double[] { axisMin, axisMax, step };
	}

	/** Horizontal grid lines and the right-aligned y-axis value labels at "nice" steps within [min, max]. */
	private void drawValueGridAndLabels(
		Graphics2D g2,
		int plotLeft,
		int plotRight,
		int plotTop,
		int plotBottom,
		double min,
		double max
	) {
		FontMetrics fm = g2.getFontMetrics();
		double step = niceStep((max - min) / TARGET_VALUE_GRID_LINES);
		for (double value = Math.ceil(min / step) * step; value <= max + 1e-9; value += step) {
			int y = yForWeight(value, plotTop, plotBottom, min, max);
			g2.setColor(COLOR_GRID);
			g2.drawLine(plotLeft, y, plotRight, y);
			g2.setColor(COLOR_AXIS);
			String label = formatValue(value);
			g2.drawString(label, plotLeft - HGAP - fm.stringWidth(label), y + fm.getAscent() / 2 - 1);
		}
	}

	/**
	 * A vertical grid line and a centered day-of-month label for the first day position, every
	 * {@value #DAY_LABEL_STEP}th position and the last. The label is derived from {@code windowEndDate}, which is the
	 * calendar date of the last (right-most) position.
	 */
	private void drawDayGridAndLabels(
		Graphics2D g2,
		int plotLeft,
		int plotRight,
		int plotTop,
		int plotBottom,
		int days,
		LocalDate windowEndDate
	) {
		FontMetrics fm = g2.getFontMetrics();
		for (int position = 1; position <= days; position++) {
			if (position != 1 && position != days && position % DAY_LABEL_STEP != 0) {
				continue;
			}
			int x = xForDay(plotLeft, plotRight, position, days);
			g2.setColor(COLOR_GRID);
			g2.drawLine(x, plotTop, x, plotBottom);
			g2.setColor(COLOR_AXIS);
			LocalDate date = windowEndDate.minusDays((long) days - position);
			String dayText = Integer.toString(date.getDayOfMonth());
			String monthText = date.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
			int dayY = plotBottom + fm.getAscent() + LABEL_GAP;
			g2.drawString(dayText, x - fm.stringWidth(dayText) / 2, dayY);
			g2.drawString(monthText, x - fm.stringWidth(monthText) / 2, dayY + fm.getHeight());
		}
	}

	private void drawWeightLine(
		Graphics2D g2,
		int plotLeft,
		int plotRight,
		int plotTop,
		int plotBottom,
		List<WeightChartData> data,
		int daysInMonth,
		double min,
		double max
	) {
		List<Point> points = new ArrayList<>();
		for (WeightChartData entry : data) {
			int x = xForDay(plotLeft, plotRight, entry.day(), daysInMonth);
			int y = yForWeight(entry.kg(), plotTop, plotBottom, min, max);
			points.add(new Point(x, y));
		}
		if (points.isEmpty()) {
			return;
		}
		g2.setColor(COLOR_WEIGHT);
		g2.setStroke(SERIES_STROKE);
		for (int i = 1; i < points.size(); i++) {
			Point from = points.get(i - 1);
			Point to = points.get(i);
			g2.drawLine(from.x, from.y, to.x, to.y);
		}
		for (Point point : points) {
			g2.fillOval(point.x - MARKER_RADIUS, point.y - MARKER_RADIUS, 2 * MARKER_RADIUS, 2 * MARKER_RADIUS);
		}
	}

	/** Draws the dotted linear trend line of the weight across the plotted day range. */
	private void drawTrend(
		Graphics2D g2,
		int plotLeft,
		int plotRight,
		int plotTop,
		int plotBottom,
		List<WeightChartData> data,
		int daysInMonth,
		double min,
		double max
	) {
		if (data.size() < 2) {
			return;
		}
		double[] xs = new double[data.size()];
		double[] ys = new double[data.size()];
		int minDay = Integer.MAX_VALUE;
		int maxDay = Integer.MIN_VALUE;
		for (int i = 0; i < data.size(); i++) {
			xs[i] = data.get(i).day();
			ys[i] = data.get(i).kg();
			minDay = Math.min(minDay, data.get(i).day());
			maxDay = Math.max(maxDay, data.get(i).day());
		}
		if (minDay == maxDay) {
			return;
		}
		Optional<TrendLine> trend = TrendLine.fit(xs, ys);
		if (trend.isEmpty()) {
			return;
		}
		TrendLine line = trend.get();
		int x1 = xForDay(plotLeft, plotRight, minDay, daysInMonth);
		int y1 = yForWeight(line.valueAt(minDay), plotTop, plotBottom, min, max);
		int x2 = xForDay(plotLeft, plotRight, maxDay, daysInMonth);
		int y2 = yForWeight(line.valueAt(maxDay), plotTop, plotBottom, min, max);
		g2.setColor(COLOR_WEIGHT);
		g2.setStroke(TREND_STROKE);
		g2.drawLine(x1, y1, x2, y2);
	}

	private void drawLegend(Graphics2D g2, int x, int y, boolean bmiPresent, boolean normalRangePresent) {
		FontMetrics fm = g2.getFontMetrics();
		int swatch = fm.getAscent();
		int baseline = y + (LEGEND_HEIGHT + fm.getAscent()) / 2 - 1;
		int swatchTop = y + (LEGEND_HEIGHT - swatch) / 2;
		int entryX = drawLegendEntry(g2, x, swatchTop, baseline, swatch, COLOR_WEIGHT, "Weight (kg)");
		if (!bmiPresent) {
			return;
		}
		entryX = drawLegendEntry(g2, entryX, swatchTop, baseline, swatch, COLOR_BMI, "BMI");
		if (normalRangePresent) {
			drawLegendEntry(g2, entryX, swatchTop, baseline, swatch, COLOR_BMI_NORMAL_LINE, "BMI-Normalbereich");
		}
	}

	private int drawLegendEntry(
		Graphics2D g2,
		int x,
		int swatchTop,
		int baseline,
		int swatch,
		Color color,
		String label
	) {
		FontMetrics fm = g2.getFontMetrics();
		g2.setColor(color);
		g2.fillRect(x, swatchTop, swatch, swatch);
		g2.setColor(COLOR_AXIS);
		g2.drawString(label, x + swatch + HGAP, baseline);
		return x + swatch + HGAP + fm.stringWidth(label) + 2 * HGAP;
	}

	/** Evenly spaces the days 1..{@code daysInMonth} across the width; a single day is centered. */
	private int xForDay(int plotLeft, int plotRight, int day, int daysInMonth) {
		if (daysInMonth <= 1) {
			return (plotLeft + plotRight) / 2;
		}
		int clampedDay = Math.max(1, Math.min(daysInMonth, day));
		return plotLeft + (int) Math.round((double) (clampedDay - 1) / (daysInMonth - 1) * (plotRight - plotLeft));
	}

	private int yForWeight(double value, int plotTop, int plotBottom, double min, double max) {
		double clamped = Math.max(min, Math.min(max, value));
		return plotBottom - (int) Math.round((clamped - min) / (max - min) * (plotBottom - plotTop));
	}

	/** Rounds a raw step up to the next "nice" value (1, 2, 5 x 10^n) for readable grid lines. */
	private static double niceStep(double rawStep) {
		if (rawStep <= 0) {
			return 1;
		}
		double magnitude = Math.pow(10, Math.floor(Math.log10(rawStep)));
		double normalized = rawStep / magnitude;
		double niceNormalized = normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 5 ? 5 : 10;
		return niceNormalized * magnitude;
	}

	private static String formatValue(double value) {
		if (value == Math.rint(value)) {
			return Integer.toString((int) Math.rint(value));
		}
		return String.format(Locale.ENGLISH, "%.1f", value);
	}
}
