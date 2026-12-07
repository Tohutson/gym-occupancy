const FIVE_MINUTES = 5 * 60 * 1000;
const MINUTE = 60 * 1000;

export function buildChartData({ chartStart, chartEnd, measured = [], predicted = [] }, predictionGapMinutes = 30) {
  const measuredByTime = new Map(measured.map((point) => [Date.parse(point.time), point]));
  const predictions = predicted
    .filter((point) => point.expectedCount != null)
    .map((point) => ({ ...point, timestamp: Date.parse(point.time) }));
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
    } else if (previous && current && current.timestamp - previous.timestamp <= predictionGapMinutes * MINUTE) {
      const fraction = (timestamp - previous.timestamp) / (current.timestamp - previous.timestamp);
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
