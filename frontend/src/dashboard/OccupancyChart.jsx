import { useMemo } from "react";
import {
  CartesianGrid, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from "recharts";
import { buildChartData } from "./chartData";
import { unavailableReadings } from "./facilities";
import { formatCount, formatTime } from "./format";

const HOUR = 60 * 60 * 1000;
const MEASURED_COLOR = "#003594";
const EXPECTED_COLOR = "#a76500";
const AXIS_STYLE = {
  tick: { fill: "#556581", fontSize: 12 },
  axisLine: false,
  tickLine: false,
};
const LINE_STYLE = {
  type: "linear",
  activeDot: { r: 5 },
  connectNulls: false,
  isAnimationActive: false,
};

function isolatedDot(points, dataKey, color) {
  return ({ cx, cy, index }) => {
    if (cx == null || cy == null || points[index]?.[dataKey] == null
      || points[index - 1]?.[dataKey] != null || points[index + 1]?.[dataKey] != null) return null;
    return <circle cx={cx} cy={cy} r={3} fill={color} />;
  };
}

function ChartTooltip({ active, label, payload, timezone, names, showMeasured }) {
  const point = payload?.[0]?.payload;
  if (!active || !point) return null;
  const unavailable = unavailableReadings(point.unavailableFloorIds, names);
  return (
    <div className="chart-tooltip">
      <strong>{formatTime(label, timezone)}</strong>
      {point.totalCount != null && <span>Measured: {formatCount(point.totalCount)} people</span>}
      {unavailable && <span>{unavailable}</span>}
      {point.expectedCount != null && <span>Expected: {formatCount(point.expectedCount)} people</span>}
      {point.sampleDays > 0 && (
        <span>Based on {showMeasured ? "at least " : ""}{point.sampleDays} matching days{showMeasured ? " per floor" : ""}</span>
      )}
    </div>
  );
}

export default function OccupancyChart({ data, names, showMeasured = false, emptyMessage }) {
  const points = useMemo(() => buildChartData(data, showMeasured ? 30 : 60), [data, showMeasured]);
  const hasMeasured = showMeasured && points.some((point) => point.totalCount != null);
  const hasPredicted = points.some((point) => point.expectedCount != null);
  const start = Date.parse(data.chartStart);
  const end = Date.parse(data.chartEnd);
  const ticks = [start, ...[3, 6, 9, 12, 15].map((hours) => start + hours * HOUR), end];
  const axisFormatter = useMemo(() => new Intl.DateTimeFormat("en-US", {
    timeZone: data.timezone, hour: "numeric",
  }), [data.timezone]);
  const maximum = Math.max(10, ...points.map((point) => Math.max(point.totalCount ?? 0, point.expectedCount ?? 0)));

  return (
    <>
      {hasMeasured || hasPredicted ? (
        <div className="chart-wrap">
          <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 540, height: 275 }}>
            <ComposedChart
              data={points}
              title={showMeasured ? "Measured and expected whole-gym occupancy" : "Expected floor occupancy"}
              margin={{ top: 12, right: 24, left: 0, bottom: 0 }}
            >
              <CartesianGrid vertical={false} stroke="#e4eaf4" />
              <XAxis
                {...AXIS_STYLE}
                dataKey="timestamp" type="number" scale="time" domain={[start, end]} ticks={ticks}
                allowDataOverflow tickFormatter={(value) => axisFormatter.format(value)}
                minTickGap={12}
              />
              <YAxis {...AXIS_STYLE} domain={[0, Math.ceil(maximum * 1.1)]} allowDecimals={false} width={38} />
              <Tooltip filterNull={false} content={
                <ChartTooltip timezone={data.timezone} names={names} showMeasured={showMeasured} />
              } />
              {hasMeasured && (
                <Line
                  {...LINE_STYLE}
                  dataKey="totalCount" name="Measured" stroke={MEASURED_COLOR} strokeWidth={3}
                  dot={isolatedDot(points, "totalCount", MEASURED_COLOR)}
                />
              )}
              {hasPredicted && (
                <Line
                  {...LINE_STYLE}
                  dataKey="expectedCount" name="Expected trend" stroke={EXPECTED_COLOR} strokeWidth={2.5}
                  strokeDasharray="7 5"
                  dot={showMeasured ? isolatedDot(points, "expectedCount", EXPECTED_COLOR) : ({ cx, cy, index }) => (
                    cx != null && cy != null && points[index]?.sampleDays > 0
                      ? <circle cx={cx} cy={cy} r={3} fill={EXPECTED_COLOR} />
                      : null
                  )}
                />
              )}
            </ComposedChart>
          </ResponsiveContainer>
        </div>
      ) : (
        <div className="chart-empty">{emptyMessage}</div>
      )}
      <div className="chart-footer">
        <div className="chart-legend">
          {showMeasured && <span><i className="legend-line" /> Measured</span>}
          <span><i className="legend-line expected-line" /> Expected trend</span>
        </div>
        <span>6 AM–11 PM · {axisFormatter.resolvedOptions().timeZone === "America/New_York" ? "Pittsburgh time" : data.timezone}</span>
      </div>
    </>
  );
}
