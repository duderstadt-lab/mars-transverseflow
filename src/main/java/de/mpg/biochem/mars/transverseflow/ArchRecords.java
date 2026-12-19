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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import de.mpg.biochem.mars.fx.molecule.AbstractMoleculeArchiveFxFrame;
import de.mpg.biochem.mars.image.DNASegment;
import de.mpg.biochem.mars.metadata.MarsMetadata;
import de.mpg.biochem.mars.metadata.MarsOMEUtils;
import de.mpg.biochem.mars.molecule.Molecule;
import de.mpg.biochem.mars.molecule.MoleculeArchive;
import de.mpg.biochem.mars.molecule.MoleculeArchiveIndex;
import de.mpg.biochem.mars.molecule.MoleculeArchiveProperties;
import de.mpg.biochem.mars.table.MarsTable;
import de.mpg.biochem.mars.util.LogBuilder;
import de.mpg.biochem.mars.util.MarsMath;
import javafx.application.Platform;

/** Adds arches and branches drawn in an Image tab to an archive. */
final class ArchRecords {

	static final String BP_LENGTH = "Arch_BpLength";

	private static final String[] BRANCH_COLUMNS = { "Branch_T",
		"Branch_Time_(s)", "Branch_X1", "Branch_Y1", "Branch_X2", "Branch_Y2",
		"Branch_R", "Branch_Length", "Branch_Root_X", "Branch_Root_Y",
		"Branch_Arch_Distance", "Branch_Position_on_Arch" };

	private ArchRecords() {}

	/**
	 * Creates a molecule for an arch, logs it in the metadata record and selects
	 * it.
	 *
	 * @param metaUID the metadata record the arch was drawn on.
	 * @param dnaLength length of the DNA in base pairs.
	 * @return UID of the molecule.
	 */
	static String create(
		final MoleculeArchive<Molecule, MarsMetadata, MoleculeArchiveProperties<Molecule, MarsMetadata>, MoleculeArchiveIndex<Molecule, MarsMetadata>> archive,
		final String metaUID, final Arch arch, final double dnaLength)
	{
		archive.getWindow().lock();
		final Molecule molecule = archive.createMolecule(MarsMath.getUUID58(),
			new MarsTable("table"));
		molecule.setMetadataUID(metaUID);
		molecule.setImage(archive.getMetadata(metaUID).getImage(0).getImageID());
		arch.setParameters(molecule);
		molecule.setParameter(BP_LENGTH, dnaLength);
		molecule.addTag("Bdv Draw DNA");
		archive.put(molecule);

		final LogBuilder builder = new LogBuilder();
		String log = LogBuilder.buildTitleBlock("Bdv Drawn DNA");
		builder.addParameter("Created DnaMolecules", molecule.getUID());
		builder.addParameter("Metadata UID", metaUID);
		log += builder.buildParameterList();
		log += "\n" + LogBuilder.endBlock();
		archive.getMetadata(metaUID).logln(log);
		archive.getWindow().unlock();

		final String uid = molecule.getUID();
		Platform.runLater(() -> ((AbstractMoleculeArchiveFxFrame<?, ?>) archive
			.getWindow()).getMoleculesTab().setSelectedMolecule(uid));
		return uid;
	}

	/**
	 * Replaces the branches of a molecule, in the columns of its table that start
	 * with Branch_, and puts it in the archive. Branches that do not start at the
	 * arch are left out.
	 *
	 * @param branches from the arch to the end of the branch, by timepoint.
	 * @param channel channel used for the time.
	 * @param cutoff the largest distance from the arch to a branch, in pixels.
	 * @throws IllegalStateException if there is nothing to add. The molecule is
	 *           left unchanged.
	 */
	static void setBranches(
		final MoleculeArchive<Molecule, MarsMetadata, MoleculeArchiveProperties<Molecule, MarsMetadata>, MoleculeArchiveIndex<Molecule, MarsMetadata>> archive,
		final Molecule molecule, final Map<Integer, DNASegment> branches,
		final int channel, final double cutoff)
	{
		final MarsTable branchTable = buildBranchTable(archive, molecule, branches,
			channel, cutoff);
		if (branchTable.getRowCount() < 1) throw new IllegalStateException(
			"No branch starts within " + cutoff +
				" pixels of the arch. Start each branch on the arch or increase the branch cutoff.");

		final MarsTable table = molecule.getTable();
		final List<String> old = new ArrayList<>();
		table.stream().filter(column -> column.getHeader().startsWith("Branch_"))
			.forEach(column -> old.add(column.getHeader()));
		old.forEach(table::removeColumn);

		// All columns must have the same length.
		final int rows = Math.max(table.getRowCount(), branchTable.getRowCount());
		fill(table, rows);
		fill(branchTable, rows);
		for (int column = 0; column < branchTable.getColumnCount(); column++)
			table.add(branchTable.get(column));

		molecule.addTag("Bdv Draw Branch");
		archive.put(molecule);
	}

	private static void fill(final MarsTable table, final int rows) {
		for (int row = table.getRowCount(); row < rows; row++) {
			table.appendRow();
			for (int column = 0; column < table.getColumnCount(); column++)
				table.setValue(column, row, Double.NaN);
		}
	}

	private static MarsTable buildBranchTable(
		final MoleculeArchive<Molecule, MarsMetadata, MoleculeArchiveProperties<Molecule, MarsMetadata>, MoleculeArchiveIndex<Molecule, MarsMetadata>> archive,
		final Molecule molecule, final Map<Integer, DNASegment> branches,
		final int channel, final double cutoff)
	{
		final Arch arch = Arch.of(molecule);
		if (arch == null) throw new IllegalStateException(
			"The selected molecule has no arch. Draw one in the Image tab of the metadata record first.");
		final double dnaLength = molecule.getParameter(BP_LENGTH);
		if (Double.isNaN(dnaLength)) throw new IllegalStateException(
			"The selected molecule has no " + BP_LENGTH +
				" parameter, the length of the DNA in base pairs.");
		final double archLength = molecule.getParameter("Arch_Length");
		final Map<Integer, Double> times = MarsOMEUtils.buildChannelToTtoDtMap(
			archive.getMetadata(molecule.getMetadataUID())).get(channel);

		final MarsTable table = new MarsTable(BRANCH_COLUMNS.length, 0);
		for (int i = 0; i < BRANCH_COLUMNS.length; i++)
			table.setColumnHeader(i, BRANCH_COLUMNS[i]);
		for (Map.Entry<Integer, DNASegment> entry : new TreeMap<>(branches)
			.entrySet())
		{
			final int t = entry.getKey();
			final DNASegment branch = entry.getValue();
			final Point2D.Double start = new Point2D.Double(branch.getX1(), branch
				.getY1());
			final BezierNearestBernstein.BNBResult root = BezierNearestBernstein
				.findNearestPoint(start, arch.top, arch.bottom, arch.topHandle,
					arch.bottomHandle);
			if (root.distance > cutoff) continue;
			if (times == null || times.get(t) == null)
				throw new IllegalStateException("The metadata record has no time for channel " +
					channel + " at T " + t + ". Choose another branch channel.");

			final double r = start.distance(branch.getX2(), branch.getY2());
			final double[] values = { t, times.get(t), branch.getX1(), branch
				.getY1(), branch.getX2(), branch.getY2(), r, r * dnaLength /
					archLength, root.point.x, root.point.y, root.distance, root.t *
						dnaLength };
			final int row = table.getRowCount();
			table.appendRow();
			for (int i = 0; i < values.length; i++)
				table.setValue(i, row, values[i]);
		}
		return table;
	}

	/** The branches of a molecule by timepoint. */
	static Map<Integer, DNASegment> getBranches(final Molecule molecule) {
		final Map<Integer, DNASegment> branches = new HashMap<>();
		final MarsTable table = molecule.getTable();
		for (String column : new String[] { "Branch_T", "Branch_X1", "Branch_Y1",
			"Branch_X2", "Branch_Y2" })
			if (!table.hasColumn(column)) return branches;
		for (int row = 0; row < table.getRowCount(); row++) {
			final double t = table.getValue("Branch_T", row);
			final DNASegment branch = new DNASegment(table.getValue("Branch_X1",
				row), table.getValue("Branch_Y1", row), table.getValue("Branch_X2",
					row), table.getValue("Branch_Y2", row));
			if (!Double.isNaN(t + branch.getX1() + branch.getY1() + branch.getX2() +
				branch.getY2())) branches.put((int) t, branch);
		}
		return branches;
	}
}
