package de.ollie.healthtracker.gui.swing.chart.bloodpressure;

public record BloodPressureNormalRanges(
	BloodPressureNormalRange systolic,
	BloodPressureNormalRange diastolic,
	BloodPressureNormalRange pulse
) {}
