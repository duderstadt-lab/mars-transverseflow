/*-
 * #%L
 * Mars command and definitions for transverse flow molecule types.
 * %%
 * Copyright (C) 2023 - 2026 Karl Duderstadt
 * %%
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 * 
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * #L%
 */

package de.mpg.biochem.mars.transverseflow;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import de.mpg.biochem.mars.fx.bdv.fx.image.MarsImagePane;
import de.mpg.biochem.mars.fx.bdv.fx.image.MoleculeOverlaySection;
import de.mpg.biochem.mars.molecule.Molecule;
import de.mpg.biochem.mars.transverseflow.commands.MarsTransverseFlowIntegrationBdvCommand;
import javafx.scene.Node;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

/**
 * The parental, leading and lagging strands of replication forks in the
 * timepoint shown.
 */
class ReplicationForkSection extends
	MoleculeOverlaySection<Map<Integer, ReplicationForkShape>>
{

	private class Strand {

		final CheckBox show;
		final ColorPicker color;
		final TextField thickness;
		final Function<ReplicationForkShape, double[]> x, y;

		Strand(final String name, final Color initial,
			final Function<ReplicationForkShape, double[]> x,
			final Function<ReplicationForkShape, double[]> y)
		{
			this.x = x;
			this.y = y;
			final String key = name.toLowerCase();
			show = checkBox(key, name, pane.isMoleculeView(),
				ReplicationForkSection.this::refresh);
			color = colorPicker(key + "Color", initial,
				ReplicationForkSection.this::repaint);
			thickness = numberField(key + "Thickness", 5,
				ReplicationForkSection.this::repaint);
			grid.addRow(grid.getRowCount(), show, new HBox(6, color, thickness));
		}

		void draw(final GraphicsContext gc, final ViewPosition view,
			final ReplicationForkShape shape)
		{
			if (!show.isSelected()) return;
			final double[] xs = x.apply(shape), ys = y.apply(shape);
			final double[] px = new double[xs.length], py = new double[xs.length];
			int n = 0;
			for (int i = 0; i < xs.length; i++) {
				if (Double.isNaN(xs[i]) || Double.isNaN(ys[i])) continue;
				px[n] = view.x(xs[i], ys[i]);
				py[n] = view.y(xs[i], ys[i]);
				n++;
			}
			gc.setStroke(color.getValue());
			gc.setLineWidth(number(thickness));
			gc.strokePolyline(px, py, n);
		}

		double distance(final ViewPosition view, final ReplicationForkShape shape,
			final double mouseX, final double mouseY)
		{
			return show.isSelected() ? ifNear(distanceToPolyline(view, x.apply(
				shape), y.apply(shape), mouseX, mouseY), number(thickness))
				: Double.POSITIVE_INFINITY;
		}
	}

	private final GridPane grid = grid();
	private final List<Strand> strands;
	private final CheckBox all;

	ReplicationForkSection(final MarsImagePane pane) {
		super(pane, "Replication fork");
		grid.addRow(0, new Label("Strand"), new Label("Color and thickness"));
		strands = Arrays.asList(new Strand("Parental", MarsImagePane.OVERLAY_COLOR,
			s -> s.parentalX, s -> s.parentalY), new Strand("Leading", Color
				.DEEPSKYBLUE, s -> s.leadingX, s -> s.leadingY), new Strand("Lagging",
					Color.HOTPINK, s -> s.laggingX, s -> s.laggingY));
		all = checkBox("all", "All molecules", false, this::refresh);
		if (pane.isMoleculeView()) wideRow(grid, all);
	}

	@Override
	protected Node getNode() {
		return grid;
	}

	@Override
	protected List<Node> getTools() {
		if (!pane.isMoleculeView()) return Collections.emptyList();
		return Arrays.asList(commandButton("Integrate Strands",
			"Measure the intensity of the strands of the selected molecule",
			MarsTransverseFlowIntegrationBdvCommand::new, command -> {
				command.setBdvView(pane);
				command.setArchive(pane.getArchive().get());
			}));
	}

	@Override
	protected boolean isShown() {
		return strands.stream().anyMatch(strand -> strand.show.isSelected());
	}

	@Override
	protected boolean isAllShown() {
		return !pane.isMoleculeView() || all.isSelected();
	}

	@Override
	protected Function<Molecule, Map<Integer, ReplicationForkShape>> describer() {
		return molecule -> {
			if (!(molecule instanceof TransverseFlowMolecule)) return null;
			final TransverseFlowMolecule fork = (TransverseFlowMolecule) molecule;
			final Map<Integer, ReplicationForkShape> shapes = new HashMap<>();
			for (int t : fork.getShapeKeys())
				shapes.put(t, fork.getShape(t));
			return shapes.isEmpty() ? null : shapes;
		};
	}

	/** The middle of the first shape, unless there is an arch to center on. */
	@Override
	protected double[] getPosition(final Molecule molecule) {
		if (Arch.of(molecule) != null) return null;
		final Map<Integer, ReplicationForkShape> shapes = describer().apply(
			molecule);
		if (shapes == null) return null;
		final ReplicationForkShape first = shapes.get(Collections.min(shapes
			.keySet()));
		final double x = middle(first.parentalX, first.leadingX, first.laggingX);
		final double y = middle(first.parentalY, first.leadingY, first.laggingY);
		return Double.isNaN(x + y) ? null : new double[] { x, y };
	}

	private static double middle(final double[]... values) {
		double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
		for (double[] strand : values)
			for (double value : strand) {
				if (Double.isNaN(value)) continue;
				min = Math.min(min, value);
				max = Math.max(max, value);
			}
		return (min + max) / 2;
	}

	@Override
	protected void prepare(final GraphicsContext gc, final ViewPosition view) {}

	@Override
	protected void draw(final GraphicsContext gc, final ViewPosition view,
		final Map<Integer, ReplicationForkShape> shapes)
	{
		final ReplicationForkShape shape = shapes.get(view.timepoint);
		if (shape != null) strands.forEach(strand -> strand.draw(gc, view, shape));
	}

	@Override
	protected double distance(final ViewPosition view,
		final Map<Integer, ReplicationForkShape> shapes, final double x,
		final double y)
	{
		final ReplicationForkShape shape = shapes.get(view.timepoint);
		return shape == null ? Double.POSITIVE_INFINITY : strands.stream()
			.mapToDouble(strand -> strand.distance(view, shape, x, y)).min()
			.getAsDouble();
	}

	/** To the right of the fork. */
	@Override
	protected Map<Integer, double[]> getLabelPositions(final Molecule molecule) {
		final Map<Integer, ReplicationForkShape> shapes = describer().apply(
			molecule);
		if (shapes == null) return null;
		final Map<Integer, double[]> positions = new HashMap<>();
		shapes.forEach((t, shape) -> {
			final double right = Stream.of(shape.parentalX, shape.leadingX,
				shape.laggingX).flatMapToDouble(Arrays::stream).filter(v -> !Double
					.isNaN(v)).max().orElse(Double.NaN);
			final double y = middle(shape.parentalY, shape.leadingY,
				shape.laggingY);
			if (!Double.isNaN(right + y)) positions.put(t, new double[] { right, y });
		});
		return positions;
	}
}
