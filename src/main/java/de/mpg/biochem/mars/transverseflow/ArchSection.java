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

import java.awt.geom.Point2D;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import de.mpg.biochem.mars.fx.bdv.fx.ViewerOverlay;
import de.mpg.biochem.mars.fx.bdv.fx.image.MarsImagePane;
import de.mpg.biochem.mars.fx.bdv.fx.image.MoleculeOverlaySection;
import de.mpg.biochem.mars.fx.dialogs.RoverConfirmationDialog;
import de.mpg.biochem.mars.fx.dialogs.RoverErrorDialog;
import de.mpg.biochem.mars.fx.molecule.AbstractMoleculeArchiveFxFrame;
import de.mpg.biochem.mars.image.DNASegment;
import de.mpg.biochem.mars.metadata.MarsMetadata;
import de.mpg.biochem.mars.molecule.Molecule;
import de.mpg.biochem.mars.molecule.MoleculeArchive;
import de.mpg.biochem.mars.molecule.MoleculeArchiveIndex;
import de.mpg.biochem.mars.molecule.MoleculeArchiveProperties;
import de.mpg.biochem.mars.transverseflow.commands.MarsTransverseDNAPeakTrackerBdvCommand;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.paint.Color;
import javafx.stage.Window;

/**
 * Arch shaped DNAs and their branches in the timepoint shown, with the tools to
 * draw them. Arches are drawn in the Image tab of the metadata records, branches
 * in that of the molecules, for the selected molecule.
 */
class ArchSection extends MoleculeOverlaySection<ArchSection.Shape> {

	private static final String DRAW_ARCH = "Draw Arch", DRAW_ARCH_TIP =
		"Click both ends of the DNA, then drag the ends and handles to fit it. Switch off to add it as a molecule";

	static final class Shape {

		Arch arch;
		// X and Y of points along the arch, to find it under the mouse.
		double[][] points;
		Map<Integer, DNASegment> branches;
	}

	private final GridPane grid = grid();
	private final CheckBox show, all;
	private final TextField thickness, radius;
	private final ColorPicker color;
	// Only for the metadata records.
	private TextField dnaLength;
	private ArchTool archTool;
	private String drawingMetaUID;
	// Only for the molecules.
	private TextField cutoff, channel;
	private BranchTool branchTool;
	private Molecule drawingMolecule;

	private ToggleButton drawButton;

	ArchSection(final MarsImagePane pane) {
		super(pane, "Arch");
		final boolean perMolecule = pane.isMoleculeView();
		show = checkBox("show", perMolecule ? "Show" : "Show all arches",
			perMolecule, this::refresh);
		all = checkBox("all", "All arches", false, this::refresh);
		color = colorPicker("color", MarsImagePane.OVERLAY_COLOR, this::repaint);
		thickness = numberField("thickness", 5, this::repaint);
		radius = numberField("radius", 5, this::repaint);
		if (perMolecule) grid.addRow(0, show, all);
		else wideRow(grid, show);
		row(grid, "Color", color);
		row(grid, "Thickness", thickness);
		row(grid, "Radius", radius);
		if (perMolecule) {
			cutoff = numberField("cutoff", 5, () -> {});
			cutoff.setTooltip(new Tooltip(
				"Largest distance from the arch to the start of a branch, in pixels"));
			channel = numberField("channel", 0, n -> n >= 0 && n == Math.rint(n),
				() -> {});
			channel.setTooltip(new Tooltip("Channel used for the time of branches"));
			row(grid, "Branch cutoff", cutoff);
			row(grid, "Branch channel", channel);
		}
		else {
			dnaLength = numberField("dnaLength", 28047, () -> {});
			dnaLength.setTooltip(new Tooltip(
				"Length of the arches drawn, in base pairs. Saved with each molecule and used for its branches."));
			row(grid, "DNA length (bp)", dnaLength);
		}
	}

	@Override
	protected Node getNode() {
		return grid;
	}

	// ---------------------------------------------------------------------
	// Overlay

	@Override
	protected boolean usesMoleculeColors() {
		return true;
	}

	@Override
	protected Color getLineColor() {
		return color.getValue();
	}

	@Override
	protected boolean isShown() {
		return show.isSelected();
	}

	@Override
	protected boolean isAllShown() {
		return !pane.isMoleculeView() || all.isSelected();
	}

	@Override
	protected Function<Molecule, Shape> describer() {
		return molecule -> {
			final Shape shape = new Shape();
			shape.arch = Arch.of(molecule);
			if (shape.arch == null) return null;
			shape.points = shape.arch.getPoints(50);
			shape.branches = ArchRecords.getBranches(molecule);
			return shape;
		};
	}

	@Override
	protected double[] getPosition(final Molecule molecule) {
		final Arch arch = Arch.of(molecule);
		return arch == null ? null : arch.getCenter();
	}

	@Override
	protected void prepare(final GraphicsContext gc, final ViewPosition view) {
		gc.setStroke(color.getValue());
		gc.setLineWidth(number(thickness));
		gc.setFill(Color.LIGHTGRAY);
	}

	@Override
	protected void draw(final GraphicsContext gc, final ViewPosition view,
		final Shape shape)
	{
		strokeArch(gc, view, shape.arch);
		fillPoint(gc, view, shape.arch.top, number(radius));
		fillPoint(gc, view, shape.arch.bottom, number(radius));
		final DNASegment branch = shape.branches.get(view.timepoint);
		// The one being drawn replaces it.
		if (branch != null && branchTool == null) strokeBranch(gc, view, branch);
	}

	/** The arch, its ends and the branch shown can be clicked. */
	@Override
	protected double distance(final ViewPosition view, final Shape shape,
		final double x, final double y)
	{
		final double width = number(thickness);
		double distance = ifNear(distanceToPolyline(view, shape.points[0],
			shape.points[1], x, y), width);
		for (Point2D.Double end : Arrays.asList(shape.arch.top,
			shape.arch.bottom))
			distance = Math.min(distance, ifNear(Math.hypot(view.x(end.x, end.y) - x,
				view.y(end.x, end.y) - y), 2 * number(radius)));
		final DNASegment b = shape.branches.get(view.timepoint);
		if (b != null) distance = Math.min(distance, ifNear(distanceToLine(x, y,
			view.x(b.getX1(), b.getY1()), view.y(b.getX1(), b.getY1()), view.x(b
				.getX2(), b.getY2()), view.y(b.getX2(), b.getY2())), width));
		return distance;
	}

	static void strokeArch(final GraphicsContext gc, final ViewPosition view,
		final Arch arch)
	{
		gc.beginPath();
		gc.moveTo(view.x(arch.top.x, arch.top.y), view.y(arch.top.x, arch.top.y));
		gc.bezierCurveTo(view.x(arch.topHandle.x, arch.topHandle.y), view.y(
			arch.topHandle.x, arch.topHandle.y), view.x(arch.bottomHandle.x,
				arch.bottomHandle.y), view.y(arch.bottomHandle.x,
					arch.bottomHandle.y), view.x(arch.bottom.x, arch.bottom.y), view.y(
						arch.bottom.x, arch.bottom.y));
		gc.stroke();
	}

	static void strokeBranch(final GraphicsContext gc, final ViewPosition view,
		final DNASegment b)
	{
		gc.strokeLine(view.x(b.getX1(), b.getY1()), view.y(b.getX1(), b.getY1()),
			view.x(b.getX2(), b.getY2()), view.y(b.getX2(), b.getY2()));
	}

	static void fillPoint(final GraphicsContext gc, final ViewPosition view,
		final Point2D.Double point, final double radius)
	{
		gc.fillOval(view.x(point.x, point.y) - radius, view.y(point.x, point.y) -
			radius, 2 * radius, 2 * radius);
	}

	// ---------------------------------------------------------------------
	// Tools

	@Override
	protected List<Node> getTools() {
		if (!pane.isMoleculeView()) {
			drawButton = metadataTool(new ToggleButton(DRAW_ARCH));
			drawButton.setTooltip(new Tooltip(
				DRAW_ARCH_TIP + "."));
			drawButton.selectedProperty().addListener((ob, o, selected) -> {
				if (selected) startArch();
				else finishArch();
			});
			final Button clear = new Button("Clear");
			clear.disableProperty().bind(drawButton.selectedProperty().not());
			clear.setOnAction(e -> archTool.clear());
			return Arrays.asList(new FlowPane(6, 6, drawButton, clear));
		}

		final Button track = commandButton("Add Track",
			"Track peaks on the selected arch and add them to its table",
			MarsTransverseDNAPeakTrackerBdvCommand::new, command -> {
				command.setBdvView(pane);
				command.setArchive(archive());
			});
		drawButton = new ToggleButton("Draw Branches");
		drawButton.setTooltip(new Tooltip(
			"In each timepoint click where the branch starts on the arch, then its end. Switch off to add them to the table of the selected molecule."));
		drawButton.disableProperty().bind(pane.moleculeSelectedProperty().not());
		drawButton.selectedProperty().addListener((ob, o, selected) -> {
			if (selected) startBranches();
			else finishBranches();
		});
		final Button remove = new Button("Remove current");
		final Button clear = new Button("Clear");
		remove.disableProperty().bind(drawButton.selectedProperty().not());
		clear.disableProperty().bind(drawButton.selectedProperty().not());
		remove.setOnAction(e -> {
			if (branchTool != null) branchTool.removeCurrent();
		});
		clear.setOnAction(e -> {
			if (branchTool != null) branchTool.clear();
		});
		return Arrays.asList(track, new FlowPane(6, 6, drawButton, remove, clear),
			metadataToolButton(DRAW_ARCH, DRAW_ARCH_TIP));
	}

	@Override
	protected void recordChanged() {
		// What is drawn belongs to the record or molecule it was started on.
		if (archTool != null && !drawingMetaUID.equals(pane.getMetadataUID()) ||
			branchTool != null && !isSelected(drawingMolecule)) drawButton
				.setSelected(false);
		super.recordChanged();
	}

	@Override
	protected void dispose() {
		archTool = null;
		branchTool = null;
		super.dispose();
	}

	private void startArch() {
		drawingMetaUID = pane.getMetadataUID();
		archTool = new ArchTool(this::repaint);
		pane.getViewer().addOverlay((ViewerOverlay) archTool);
		pane.getViewer().setMouseTool(archTool);
	}

	private void finishArch() {
		if (archTool == null) return;
		final Arch arch = archTool.getArch();
		final String metaUID = drawingMetaUID;
		final double length = number(dnaLength);
		pane.getViewer().setMouseTool(null);
		pane.getViewer().removeOverlay((ViewerOverlay) archTool);
		archTool = null;
		if (arch != null) confirm("Create a molecule record from the drawn arch?",
			"Creating molecule record...", () -> ArchRecords.create(archive(),
				metaUID, arch, length));
	}

	private void startBranches() {
		drawingMolecule = pane.getSelectedMolecule();
		if (Arch.of(drawingMolecule) == null) {
			// Not from within the change of the button.
			Platform.runLater(() -> {
				drawButton.setSelected(false);
				showError(
					"The selected molecule has no arch. Draw one in the Image tab of the metadata record first.");
			});
			return;
		}
		branchTool = new BranchTool(() -> pane.getViewer().state()
			.getCurrentTimepoint(), this::repaint);
		pane.getViewer().addOverlay((ViewerOverlay) branchTool);
		pane.getViewer().setMouseTool(branchTool);
	}

	private void finishBranches() {
		if (branchTool == null) return;
		final Map<Integer, DNASegment> branches = branchTool.getBranches();
		final Molecule drawnOn = drawingMolecule;
		final int c = (int) number(channel);
		final double distance = number(cutoff);
		pane.getViewer().setMouseTool(null);
		pane.getViewer().removeOverlay((ViewerOverlay) branchTool);
		branchTool = null;
		if (!branches.isEmpty()) confirm("Add the drawn branches (" + branches
			.size() + ") to molecule " + drawnOn.getUID() +
			"? They replace its current branches.", "Adding branches...", () -> {
				// The record in use, it may have been loaded again since.
				final Molecule molecule = isSelected(drawnOn) ? pane
					.getSelectedMolecule() : archive().get(drawnOn.getUID());
				try {
					ArchRecords.setBranches(archive(), molecule, branches, c, distance);
				}
				catch (IllegalStateException e) {
					Platform.runLater(() -> showError(e.getMessage()));
				}
			});
	}

	private boolean isSelected(final Molecule molecule) {
		final Molecule selected = pane.getSelectedMolecule();
		return selected != null && selected.getUID().equals(molecule.getUID());
	}

	private
		MoleculeArchive<Molecule, MarsMetadata, MoleculeArchiveProperties<Molecule, MarsMetadata>, MoleculeArchiveIndex<Molecule, MarsMetadata>>
		archive()
	{
		return pane.getArchive().get();
	}

	private Window window() {
		return pane.getScene().getWindow();
	}

	private void showError(final String message) {
		new RoverErrorDialog(window(), message).show();
	}

	/** Asks the user, then runs the task while the archive is locked. */
	private void confirm(final String question, final String message,
		final Runnable task)
	{
		// Not from within the change that ended the drawing.
		Platform.runLater(() -> {
			if (pane.getArchive() == null || pane.getScene() == null) return;
			new RoverConfirmationDialog(window(), question, "Yes", "No")
				.showAndWait().ifPresent(result -> {
					if (result.getButtonData().isDefaultButton())
						((AbstractMoleculeArchiveFxFrame<?, ?>) archive().getWindow())
							.runTask(task, message);
				});
		});
	}
}
