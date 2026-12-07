import { AQUATICS_AREAS, floorName, floorNumber, floorReading } from "./facilities";
import { formatCount, formatTime } from "./format";
import { trendLink } from "./route";

const MIDDLE_FLOOR_WIDTH = 86;

// Offsets and widths follow the nine bands in the supplied cutaway, from roof to lobby.
const LEVELS = [
  { number: 9, offset: 9, width: 91, area: "Indoor track" },
  { number: 8, offset: 9, width: 91, area: "Sky gym" },
  { number: 7 },
  { number: 6, width: MIDDLE_FLOOR_WIDTH },
  { number: 5, width: MIDDLE_FLOOR_WIDTH },
  { number: 4, width: MIDDLE_FLOOR_WIDTH, area: "Cycling studio" },
  { number: 3, width: 52 },
  { number: 2, offset: 4, width: 48 },
  { number: 1, offset: 4, width: 48, area: "Lobby" },
];

function FloorTile({ floor, name, area, weekday, timezone, refreshFailed }) {
  const reading = floor ? floorReading(floor, refreshFailed) : { label: "Untracked", tone: "missing" };
  const content = (
    <>
      <span className="floor-band-name">{name}</span>
      {area && <span className="floor-area">{area}</span>}
      <span className="floor-reading">{reading.label}</span>
    </>
  );
  const className = `floor-band floor-band--${reading.tone}`;
  if (!floor) return <span className={className}>{content}</span>;

  const description = [name, reading.label];
  if (reading.comparison) {
    description.push(reading.comparison);
    if (floor.weekdayAverage != null) {
      description.push(`Average on ${weekday}s: ${formatCount(floor.weekdayAverage)} people`);
    }
  }
  if (floor.measuredAt) {
    description.push(`Last reading at ${formatTime(floor.measuredAt, timezone)}`);
  }

  return (
    <a
      className={className}
      href={trendLink(floor.facilityId, weekday)}
      aria-label={[...description, "View trend"].join(". ")}
      title={description.join(" · ")}
    >
      {content}
    </a>
  );
}

function FloorBand({ offset = 0, width = 100, children }) {
  return <li style={{ "--floor-offset": `${offset}%`, "--floor-width": `${width}%` }}>{children}</li>;
}

function AquaticsTiles({ readingsById, ...readingProps }) {
  return (
    <>
      <span className="floor-band floor-band-name">Floor 5</span>
      <div className="floor-areas">
        {AQUATICS_AREAS.map(({ facilityId, name }) => (
          <FloorTile
            key={facilityId}
            name={name}
            floor={readingsById.get(facilityId) ?? { facilityId, status: "MISSING" }}
            {...readingProps}
          />
        ))}
      </div>
    </>
  );
}

export default function FloorCutaway({ floors, weekday, timezone, refreshFailed }) {
  const floorsByNumber = new Map(floors.map((floor) => [floorNumber(floor.facilityId), floor]));
  const readingsById = new Map(floors.map((floor) => [floor.facilityId, floor]));
  const levels = LEVELS.map((level) => ({ ...level, floor: floorsByNumber.get(level.number) }));
  const buildingIds = new Set([
    ...levels.map(({ floor }) => floor?.facilityId),
    ...AQUATICS_AREAS.map(({ facilityId }) => facilityId),
  ]);
  const extraFloors = floors.filter((floor) => !buildingIds.has(floor.facilityId));
  const readingProps = { weekday, timezone, refreshFailed };

  return (
    <section className="floor-panel" aria-labelledby="floor-heading">
      <div className="floor-panel-heading">
        <h2 id="floor-heading">Right now</h2>
        <span className="floor-panel-kicker">By floor</span>
      </div>
      <p className="floor-description">
        Colors compare live counts with the average for past {weekday}s. Select an area to see its trend.
      </p>
      <ul className="cutaway" aria-label="Recreation and Wellness Center floors">
        {levels.map(({ number, offset, width, area, floor }) => (
          <FloorBand key={number} offset={offset} width={width}>
            {number === 5 ? (
              <AquaticsTiles readingsById={readingsById} {...readingProps} />
            ) : (
              <FloorTile floor={floor} name={floor ? floorName(floor) : `Floor ${number}`} area={area} {...readingProps} />
            )}
          </FloorBand>
        ))}
      </ul>
      {extraFloors.length > 0 && (
        <ul className="cutaway cutaway-extra" aria-label="Additional reporting floors">
          {extraFloors.map((floor) => (
            <FloorBand key={floor.facilityId}>
              <FloorTile floor={floor} name={floorName(floor)} {...readingProps} />
            </FloorBand>
          ))}
        </ul>
      )}
      <ul className="floor-legend" aria-label="Floor occupancy color key">
        <li><i className="quiet-swatch" /> Below average</li>
        <li><i className="moderate-swatch" /> Near average</li>
        <li><i className="busy-swatch" /> Above average</li>
        <li><i className="unavailable-swatch" /> Comparison unavailable</li>
      </ul>
    </section>
  );
}
