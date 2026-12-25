import type { ImgwWarning } from '../src/types/weather.ts';
import { selectCountyWarnings, type RawImgwWarningRecord } from '../src/utils/imgwWarnings.ts';
import { findCountyTeryt } from './polandCounties.ts';

/** Active warnings issued for the county (powiat) that contains the given point. */
export function matchImgwWarningsForLocation(
  warnings: RawImgwWarningRecord[],
  lat: number,
  lng: number
): ImgwWarning[] {
  return warnings.length > 0 ? selectCountyWarnings(warnings, findCountyTeryt(lat, lng)) : [];
}
