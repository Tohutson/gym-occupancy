const FIVE_MINUTES = 5 * 60 * 1000;
const HALF_HOUR = 30 * 60 * 1000;

export function buildChartData({ chartStart, chartEnd, measured = [], predicted = [] }) {
  const measuredByTime = new Map(measured.map((point) => [Date.parse(point.time), point]));
  const predictions = predicted.map((point) => ({ ...point, timestamp: Date.parse(point.time) }));
  const points = [];
  const start = Date.parse(chartStart);
  const end = Date.parse(chartEnd);
  let nextPrediction = 0;

  for (let timestamp = start; timestamp <= end; timestamp += FIVE_MINUTES) {
    while (predictions[nextPrediction]?.timestamp < timestamp) nextPrediction++;
    const current = predictions[nextPrediction];
    const previous = predictions[nextPrediction - 1];
    let expectedCount = null;
    let sampleDays = null;
    if (current?.timestamp === timestamp) {
      expectedCount = current.expectedCount;
      sampleDays = current.sampleDays;
    } else if (previous?.expectedCount != null && current?.expectedCount != null
      && current.timestamp - previous.timestamp === HALF_HOUR) {
      // Interpolate only between adjacent predictions so missing history leaves a gap.
      const fraction = (timestamp - previous.timestamp) / HALF_HOUR;
      expectedCount = previous.expectedCount + (current.expectedCount - previous.expectedCount) * fraction;
    }

    const observation = measuredByTime.get(timestamp);
    points.push({
      timestamp,
      totalCount: observation?.totalCount ?? null,
      unavailableFloorIds: observation?.unavailableFloorIds ?? [],
      expectedCount,
      sampleDays,
    });
  }
  return points;
}
