/**
 * Small hand-drawn-style sunflower for the send button — eight yellow
 * petals around a dark amber centre. No standard icon set has a sunflower
 * glyph, so this is a one-off inline SVG rather than an icon-font
 * reference. See product-spec.md §3 / decisions-log.md 2026-08-09.
 */
export function SunflowerIcon() {
	const petalAngles = Array.from({ length: 8 }, (_, i) => (360 / 8) * i);

	return (
		<svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
			{petalAngles.map((angle) => (
				<ellipse
					key={angle}
					cx="12"
					cy="5.2"
					rx="2.6"
					ry="4.4"
					fill="#f5c518"
					transform={`rotate(${angle} 12 12)`}
				/>
			))}
			<circle cx="12" cy="12" r="4" fill="#8a5a13" />
		</svg>
	);
}
