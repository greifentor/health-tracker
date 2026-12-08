package de.ollie.healthtracker.gui.swing.chart.bloodpressure;

import static de.ollie.healthtracker.gui.swing.Constants.HGAP;

import de.ollie.healthtracker.gui.swing.chart.PlotArea;
import de.ollie.healthtracker.gui.swing.chart.TrendLine;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Stroke;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Draws the graphs that result from the chart data: one line with markers per series (systolic, diastolic, pulse) and
 * the matching legend. Holds no mutable state, so a single instance can be reused for every repaint.
 */
class BloodPressureChartGraphRenderer {

	private static final int MARKER_RADIUS = 3;

	private static final int NORMAL_BAND_ALPHA = 30;

	private static final Color COLOR_AXIS = Color.DARK_GRAY;
	private static final Color COLOR_DISABLED = new Color(0xB0B0B0);
	private static final Stroke SERIES_STROKE = new BasicStroke(2f);
	private static final Stroke TREND_STROKE = new BasicStroke(
		1.5f,
		BasicStroke.CAP_BUTT,
		BasicStroke.JOIN_MITER,
		1f,
		new float[] { 2f, 3f },
		0f
	);
	private static final Stroke BOUND_STROKE = new BasicStroke(
		1f,
		BasicStroke.CAP_BUTT,
		BasicStroke.JOIN_MITER,
		1f,
		new float[] { 4f, 3f },
		0f
	);

	private static final List<BpSeries> SERIES = List.of(
		new BpSeries(
			"Systolic",
			new Color(0xC0392B),
			BloodPressureChartData::systolic,
			BloodPressureNormalRanges::systolic
		),
		new BpSeries(
			"Diastolic",
			new Color(0x2980B9),
			BloodPressureChartData::diastolic,
			BloodPressureNormalRanges::diastolic
		),
		new BpSeries("Pulse", new Color(0x8E44AD), BloodPressureChartData::pulse, BloodPressureNormalRanges::pulse)
	);

	/** The labels of the selectable series, in legend order, for building the visibility toggles. */
	static final List<String> SERIES_LABELS = SERIES.stream().map(BpSeries::label).toList();

	void draw(
		Graphics2D g2,
		PlotArea area,
		List<BloodPressureChartData> data,
		int daysInMonth,
		int legendTop,
		int legendHeight,
		Set<String> hiddenSeries,
		BloodPressureNormalRanges normalRanges
	) {
		SERIES.forEach(series -> {
			if (!hiddenSeries.contains(series.label())) {
				drawNormalRange(g2, area, series, normalRanges);
			}
		});
		SERIES.forEach(series -> {
			if (!hiddenSeries.contains(series.label())) {
				drawSeries(g2, area, data, daysInMonth, series);
				drawTrend(g2, area, data, daysInMonth, series);
			}
		});
		drawLegend(g2, area.left(), legendTop, legendHeight, hiddenSeries);
	}

	private void drawNormalRange(Graphics2D g2, PlotArea area, BpSeries series, BloodPressureNormalRanges normalRanges) {
		if (normalRanges == null) {
			return;
		}
		BloodPressureNormalRange range = series.rangeAccessor().apply(normalRanges);
		if (range == null) {
			return;
		}
		boolean lowerVisible = isBoundVisible(area, range.lowerBound());
		boolean upperVisible = isBoundVisible(area, range.upperBound());
		if (!lowerVisible && !upperVisible) {
			return;
		}
		if (lowerVisible && upperVisible && range.upperBound() > range.lowerBound()) {
			int yTop = area.yFor((int) Math.round(range.upperBound()));
			int yBottom = area.yFor((int) Math.round(range.lowerBound()));
			g2.setColor(bandColor(series.color()));
			g2.fillRect(area.left(), yTop, area.right() - area.left(), yBottom - yTop);
		}
		g2.setColor(series.color());
		g2.setStroke(BOUND_STROKE);
		if (lowerVisible) {
			int y = area.yFor((int) Math.round(range.lowerBound()));
			g2.drawLine(area.left(), y, area.right(), y);
		}
		if (upperVisible) {
			int y = area.yFor((int) Math.round(range.upperBound()));
			g2.drawLine(area.left(), y, area.right(), y);
		}
	}

	private boolean isBoundVisible(PlotArea area, double bound) {
		return bound > 0 && bound >= area.minValue() && bound <= area.maxValue();
	}

	private Color bandColor(Color base) {
		return new Color(base.getRed(), base.getGreen(), base.getBlue(), NORMAL_BAND_ALPHA);
	}

	private void drawSeries(
		Graphics2D g2,
		PlotArea area,
		List<BloodPressureChartData> data,
		int daysInMonth,
		BpSeries series
	) {
		List<Point> points = computePoints(area, data, daysInMonth, series);
		if (points.isEmpty()) {
			return;
		}
		g2.setColor(series.color());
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

	/** Draws the dotted linear trend line of the series (in its color) across the plotted day range. */
	private void drawTrend(
		Graphics2D g2,
		PlotArea area,
		List<BloodPressureChartData> data,
		int daysInMonth,
		BpSeries series
	) {
		if (data.size() < 2) {
			return;
		}
		double[] xs = new double[data.size()];
		double[] ys = new double[data.size()];
		int minDay = Integer.MAX_VALUE;
		int maxDay = Integer.MIN_VALUE;
		for (int i = 0; i < data.size(); i++) {
			int day = data.get(i).day();
			xs[i] = day;
			ys[i] = series.valueAccessor().applyAsInt(data.get(i));
			minDay = Math.min(minDay, day);
			maxDay = Math.max(maxDay, day);
		}
		if (minDay == maxDay) {
			return;
		}
		Optional<TrendLine> trend = TrendLine.fit(xs, ys);
		if (trend.isEmpty()) {
			return;
		}
		TrendLine line = trend.get();
		int x1 = area.xFor(clampDay(minDay, daysInMonth) - 1, daysInMonth);
		int y1 = area.yFor(clampValue(area, (int) Math.round(line.valueAt(minDay))));
		int x2 = area.xFor(clampDay(maxDay, daysInMonth) - 1, daysInMonth);
		int y2 = area.yFor(clampValue(area, (int) Math.round(line.valueAt(maxDay))));
		g2.setColor(series.color());
		g2.setStroke(TREND_STROKE);
		g2.drawLine(x1, y1, x2, y2);
	}

	/** Maps each data point of the series to its pixel position within the plot area. */
	private List<Point> computePoints(
		PlotArea area,
		List<BloodPressureChartData> data,
		int daysInMonth,
		BpSeries series
	) {
		List<Point> points = new ArrayList<>();
		for (BloodPressureChartData entry : data) {
			int x = area.xFor(clampDay(entry.day(), daysInMonth) - 1, daysInMonth);
			int y = area.yFor(clampValue(area, series.valueAccessor().applyAsInt(entry)));
			points.add(new Point(x, y));
		}
		return points;
	}

	private void drawLegend(Graphics2D g2, int x, int top, int height, Set<String> hiddenSeries) {
		for (BpSeries series : SERIES) {
			x = drawLegendEntry(g2, x, top, height, series, hiddenSeries.contains(series.label()));
		}
	}

	/** Draws a single legend swatch with its label (greyed out when the series is hidden) and returns the x position for the next entry. */
	private int drawLegendEntry(Graphics2D g2, int x, int top, int height, BpSeries series, boolean hidden) {
		FontMetrics fm = g2.getFontMetrics();
		int swatch = fm.getAscent();
		g2.setColor(hidden ? COLOR_DISABLED : series.color());
		g2.fillRect(x, top + (height - swatch) / 2, swatch, swatch);
		g2.setColor(hidden ? COLOR_DISABLED : COLOR_AXIS);
		g2.drawString(series.label(), x + swatch + HGAP, top + (height + fm.getAscent()) / 2 - 1);
		return x + swatch + HGAP + fm.stringWidth(series.label()) + 3 * HGAP;
	}

	private static int clampDay(int day, int daysInMonth) {
		return Math.max(1, Math.min(daysInMonth, day));
	}

	private static int clampValue(PlotArea area, int value) {
		return Math.max(area.minValue(), Math.min(area.maxValue(), value));
	}

	/** One graph: its legend label, color, the value it reads from a {@link BloodPressureChartData} and the normal range it reads from the {@link BloodPressureNormalRanges}. */
	private record BpSeries(
		String label,
		Color color,
		ToIntFunction<BloodPressureChartData> valueAccessor,
		Function<BloodPressureNormalRanges, BloodPressureNormalRange> rangeAccessor
	) {}
}
