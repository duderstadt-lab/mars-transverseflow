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

import de.mpg.biochem.mars.molecule.Molecule;

/**
 * An arch shaped DNA: a cubic Bezier curve from the top to the bottom end, with
 * a handle for each end. Saved in the parameters of a molecule.
 */
public class Arch {

	private static final String[] PARAMETERS = { "Dna_Top_X1", "Dna_Top_Y1",
		"Dna_Bottom_X2", "Dna_Bottom_Y2", "Arch_Handle_Top_X1",
		"Arch_Handle_Top_Y1", "Arch_Handle_Bottom_X1", "Arch_Handle_Bottom_Y1" };

	public final Point2D.Double top, bottom, topHandle, bottomHandle;

	public Arch(final Point2D.Double top, final Point2D.Double bottom,
		final Point2D.Double topHandle, final Point2D.Double bottomHandle)
	{
		this.top = top;
		this.bottom = bottom;
		this.topHandle = topHandle;
		this.bottomHandle = bottomHandle;
	}

	/** The arch of a molecule, or null if it has none. */
	public static Arch of(final Molecule molecule) {
		if (molecule == null) return null;
		final double[] v = new double[PARAMETERS.length];
		for (int i = 0; i < v.length; i++) {
			if (!molecule.hasParameter(PARAMETERS[i])) return null;
			v[i] = molecule.getParameter(PARAMETERS[i]);
			if (Double.isNaN(v[i])) return null;
		}
		return new Arch(new Point2D.Double(v[0], v[1]), new Point2D.Double(v[2],
			v[3]), new Point2D.Double(v[4], v[5]), new Point2D.Double(v[6], v[7]));
	}

	/** Sets the parameters of a molecule to this arch and its length. */
	void setParameters(final Molecule molecule) {
		final double[] v = { top.x, top.y, bottom.x, bottom.y, topHandle.x,
			topHandle.y, bottomHandle.x, bottomHandle.y };
		for (int i = 0; i < v.length; i++)
			molecule.setParameter(PARAMETERS[i], v[i]);
		molecule.setParameter("Arch_Length", getLength());
	}

	/** Length along the curve in pixels. */
	public double getLength() {
		return BezierLength.length(top, topHandle, bottomHandle, bottom);
	}

	/** X and Y of {@code n} points along the curve, with both ends. */
	double[][] getPoints(final int n) {
		final double[][] points = new double[2][n];
		for (int i = 0; i < n; i++) {
			final double u = i / (n - 1.0), v = 1 - u;
			final double a = v * v * v, b = 3 * v * v * u, c = 3 * v * u * u, d = u *
				u * u;
			points[0][i] = a * top.x + b * topHandle.x + c * bottomHandle.x + d *
				bottom.x;
			points[1][i] = a * top.y + b * topHandle.y + c * bottomHandle.y + d *
				bottom.y;
		}
		return points;
	}

	/** The middle of the curve. */
	double[] getCenter() {
		return new double[] { (top.x + 3 * topHandle.x + 3 * bottomHandle.x +
			bottom.x) / 8, (top.y + 3 * topHandle.y + 3 * bottomHandle.y +
				bottom.y) / 8 };
	}
}
