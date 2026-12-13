/**
 * Signs the app can draw. Their meanings come from each question bank, since wording and handbook
 * citations differ by jurisdiction. Order matches docs/question-bank.schema.json.
 */
export const SIGN_INFO = {
  STOP_OCTAGON: { label: 'Stop Sign (Octagon)', shapeAndColor: 'Red 8-sided octagon' },
  YIELD_TRIANGLE: {
    label: 'Yield Sign (Downward Triangle)',
    shapeAndColor: 'Red and white downward triangle',
  },
  SCHOOL_PENTAGON: {
    label: 'School Zone / Crossing (Pentagon)',
    shapeAndColor: 'Yellow 5-sided pentagon',
  },
  NO_PASSING_PENNANT: {
    label: 'No Passing Zone (Pennant)',
    shapeAndColor: 'Yellow pennant on left side of road',
  },
  RAILROAD_CIRCLE: {
    label: 'Railroad Advance Warning (Round)',
    shapeAndColor: 'Yellow circle with black X and R R',
  },
  RAILROAD_CROSSBUCK: { label: 'Railroad Crossbuck', shapeAndColor: 'White X-shaped crossbuck' },
  WORK_ZONE_ORANGE: {
    label: 'Construction & Maintenance Work Zone',
    shapeAndColor: 'Black symbol/lettering on orange diamond',
  },
  WARNING_CURVE: {
    label: 'Curve Ahead (Curve Right)',
    shapeAndColor: 'Yellow diamond with black curved arrow',
  },
  WARNING_MERGE: { label: 'Merging Traffic', shapeAndColor: 'Yellow diamond with merging arrow' },
  WARNING_SLIPPERY: {
    label: 'Slippery When Wet',
    shapeAndColor: 'Yellow diamond with skidding vehicle symbol',
  },
  WARNING_TWO_WAY: {
    label: 'Two-Way Traffic Ahead',
    shapeAndColor: 'Yellow diamond with opposing arrows',
  },
  DO_NOT_ENTER: {
    label: 'Do Not Enter',
    shapeAndColor: 'White square with red circle and white bar',
  },
  REGULATORY_RECTANGLE: {
    label: 'Regulatory Sign (Vertical Rectangle)',
    shapeAndColor: 'White vertical rectangle with black lettering',
  },
  GUIDE_GREEN: {
    label: 'Destination & Distance Guide',
    shapeAndColor: 'White lettering on green rectangle',
  },
  STOP_AHEAD: {
    label: 'Stop Ahead',
    shapeAndColor: 'Yellow diamond with an arrow pointing to a red stop symbol',
  },
  SIGNAL_AHEAD: { label: 'Signal Ahead', shapeAndColor: 'Yellow diamond with a traffic light symbol' },
  WARNING_RIGHT_TURN: {
    label: 'Right Turn',
    shapeAndColor: 'Yellow diamond with a right-angle arrow turning right',
  },
  CROSS_ROAD: {
    label: 'Cross Road',
    shapeAndColor: 'Yellow diamond with a plus-shaped intersection symbol',
  },
  SIDE_ROAD: {
    label: 'Side Road',
    shapeAndColor: 'Yellow diamond with a road branching off to the right',
  },
} as const;

export type SignType = keyof typeof SIGN_INFO;

export const SIGN_TYPES = Object.keys(SIGN_INFO) as SignType[];

export function signTypeOrNull(name: string | null | undefined): SignType | null {
  return name != null && Object.hasOwn(SIGN_INFO, name) ? (name as SignType) : null;
}
