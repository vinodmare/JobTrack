type ChartPoint = { label: string; value: number };

function pointCoordinates(points: ChartPoint[], width: number, height: number, padding = 6) {
  const values = points.map((point) => point.value);
  const min = Math.min(0, ...values);
  const max = Math.max(1, ...values);
  const span = max - min || 1;
  return points.map((point, index) => ({
    x: padding + (points.length < 2 ? (width - padding * 2) / 2 : index * (width - padding * 2) / (points.length - 1)),
    y: height - padding - ((point.value - min) / span) * (height - padding * 2),
  }));
}

export function MiniSparkline({ values, label }: { values: number[]; label: string }) {
  const points = pointCoordinates(values.map((value, index) => ({ label: String(index + 1), value })), 100, 32, 3);
  const path = points.map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ');
  return <svg className="mini-sparkline" viewBox="0 0 100 32" role="img" aria-label={label}>
    <path d={path} fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
  </svg>;
}

export function TrendChart({ points, label }: { points: ChartPoint[]; label: string }) {
  const coordinates = pointCoordinates(points, 600, 190, 14);
  const path = coordinates.map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ');
  const area = `${path} L${coordinates.at(-1)?.x ?? 586},190 L${coordinates[0]?.x ?? 14},190 Z`;
  const tickIndexes = points.length > 6 ? [0, Math.round((points.length - 1) / 2), points.length - 1] : points.map((_, index) => index);
  return <div className="trend-chart">
    <svg viewBox="0 0 600 190" role="img" aria-label={label}>
      <defs><linearGradient id="velocity-fill" x1="0" x2="0" y1="0" y2="1"><stop offset="0%" stopColor="var(--primary)" stopOpacity=".2" /><stop offset="100%" stopColor="var(--primary)" stopOpacity="0" /></linearGradient></defs>
      {[0, 1, 2].map((row) => <line key={row} x1="14" x2="586" y1={35 + row * 58} y2={35 + row * 58} className="chart-gridline" />)}
      <path d={area} fill="url(#velocity-fill)" />
      <path d={path} fill="none" stroke="var(--primary)" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
      {coordinates.map((point, index) => <circle key={index} cx={point.x} cy={point.y} r={points.length < 8 ? 4 : 2.7} fill="var(--surface)" stroke="var(--primary)" strokeWidth="2" />)}
    </svg>
    <div className="trend-ticks">{tickIndexes.map((index) => <span key={index}>{points[index]?.label}</span>)}</div>
  </div>;
}

export function FunnelBars({ rows }: { rows: Array<{ label: string; value: number; color: string }> }) {
  const maximum = Math.max(1, ...rows.map((row) => row.value));
  return <ol className="funnel-bars">{rows.map((row) => <li key={row.label}>
    <span className="funnel-label">{row.label}</span>
    <span className="funnel-track"><span style={{ width: `${Math.max(row.value ? 7 : 0, (row.value / maximum) * 100)}%`, background: row.color }} /></span>
    <strong>{row.value}</strong>
  </li>)}</ol>;
}
