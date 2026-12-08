package de.ollie.healthtracker.gui.swing.chart.weight;

/**
 * A single data point for the {@link WeightChartJComponent}: the (averaged) weight of one day of the month and the body
 * mass index derived from it. The {@code day} (1-31) is plotted on the x-axis, the {@code kg} value on the (configurable)
 * left y-axis and the {@code bmi} value on the right y-axis. A non-positive {@code bmi} means it could not be computed
 * (no configured body height) and is not plotted.
 */
public record WeightChartData(int day, double kg, double bmi) {}
