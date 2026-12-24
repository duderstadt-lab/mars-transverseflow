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

import de.mpg.biochem.mars.image.DNASegment;
import de.mpg.biochem.mars.molecule.DnaMolecule;
import de.mpg.biochem.mars.molecule.Molecule;

/**
 * An arch shaped DNA: a cubic Bezier curve from the start to the end, with
 * a handle for each end. Saved in the parameters of a molecule.
 */
public class Arch {

	// X and Y of the handles of the start and the end.
	private static final String[] HANDLES = { "Arch_Handle_Start_X1",
		"Arch_Handle_Start_Y1", "Arch_Handle_End_X1", "Arch_Handle_End_Y1" };

	// Names in older archives, in the same order.
	private static final String[] OLD_HANDLES = { "Arch_Handle_Top_X1",
		"Arch_Handle_Top_Y1", "Arch_Handle_Bottom_X1", "Arch_Handle_Bottom_Y1" };

	public final Point2D.Double start, end, startHandle, endHandle;

	public Arch(final Point2D.Double start, final Point2D.Double end,
		final Point2D.Double startHandle, final Point2D.Double endHandle)
	{
		this.start = start;
		this.end = end;
		this.startHandle = startHandle;
		this.endHandle = endHandle;
	}

	/**
	 * The arch of a molecule, or null if it has none. Also reads the parameters of
	 * older archives, where the start was called top and the end bottom.
	 */
	public static Arch of(final Molecule molecule) {
		if (molecule == null) return null;
		final DNASegment dna = DnaMolecule.getDNASegment(molecule);
		double[] v = getHandles(molecule, HANDLES);
		if (v == null) v = getHandles(molecule, OLD_HANDLES);
		if (dna == null || v == null) return null;
		return new Arch(new Point2D.Double(dna.getX1(), dna.getY1()),
			new Point2D.Double(dna.getX2(), dna.getY2()), new Point2D.Double(v[0],
				v[1]), new Point2D.Double(v[2], v[3]));
	}

	private static double[] getHandles(final Molecule molecule,
		final String[] names)
	{
		final double[] v = new double[names.length];
		for (int i = 0; i < v.length; i++) {
			// NaN if there is none.
			v[i] = molecule.getParameter(names[i]);
			if (Double.isNaN(v[i])) return null;
		}
		return v;
	}

	/** Sets the parameters of a molecule to this arch and its length. */
	void setParameters(final Molecule molecule) {
		DnaMolecule.setDNASegment(molecule, new DNASegment(start.x, start.y, end.x,
			end.y));
		final double[] v = { startHandle.x, startHandle.y, endHandle.x,
			endHandle.y };
		for (int i = 0; i < v.length; i++) {
			molecule.setParameter(HANDLES[i], v[i]);
			if (molecule.hasParameter(OLD_HANDLES[i])) molecule.removeParameter(
				OLD_HANDLES[i]);
		}
		molecule.setParameter("Arch_Length", getLength());
	}

	/** Length along the curve in pixels. */
	public double getLength() {
		return BezierLength.length(start, startHandle, endHandle, end);
	}

	/** X and Y of {@code n} points along the curve, with both ends. */
	double[][] getPoints(final int n) {
		final double[][] points = new double[2][n];
		for (int i = 0; i < n; i++) {
			final double u = i / (n - 1.0), v = 1 - u;
			final double a = v * v * v, b = 3 * v * v * u, c = 3 * v * u * u, d = u *
				u * u;
			points[0][i] = a * start.x + b * startHandle.x + c * endHandle.x + d *
				end.x;
			points[1][i] = a * start.y + b * startHandle.y + c * endHandle.y + d *
				end.y;
		}
		return points;
	}

	/** The middle of the curve. */
	double[] getCenter() {
		return new double[] { (start.x + 3 * startHandle.x + 3 * endHandle.x +
			end.x) / 8, (start.y + 3 * startHandle.y + 3 * endHandle.y +
				end.y) / 8 };
	}
}
