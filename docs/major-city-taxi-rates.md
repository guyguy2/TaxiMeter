# Major City Taxi Fare Rates (Time, Distance & Surcharges)

- **Verified on:** `2026-12-08`
- **Purpose:** Sourced reference table of official regulated street-hail taxi meter rates across 13 major US and international cities, feeding TaxiMeter's default rate seeds and Wave 5 (`W5.1`, `W5.2`, `W5.7`) bundled JSON dataset.
- **Note on estimates:** TaxiMeter is a passenger-side fare estimator, not a certified meter. Where a city's official tariff includes an initial distance in the flag drop or uses tiered distance/time-of-day tariffs, those model gaps are explicitly noted below for Wave 5 (`W5.7`).

## Summary Comparison Table

| City | Regulator | Unit | Flag Drop | Distance Rate | Wait / Slow Traffic | Speed Threshold | Minimum Fare | Key Metered Surcharges |
|---|---|---|---:|---:|---:|---:|---:|---|
| **New York City** | NYC TLC | `MILE` | `$3.00` | `$3.50/mi` (`$0.70` / 1/5 mi) | `$0.70/min` (`$42.00/hr`) | `12.0 mph` | `$3.00` | `$1.00` Improvement, `$0.50` MTA State, `$1.00` Overnight (20:00-06:00), `$2.50` Weekday Rush (16:00-20:00), `$2.50` Manhattan Congestion (<96th St), `$0.75` MTA Congestion Toll (<60th St) |
| **San Francisco** | SFMTA | `MILE` | `$4.15` *(incl. 1/5 mi)* | `$3.25/mi` (`$0.65` / 1/5 mi) | `$0.65/min` (`$39.00/hr`) | `12.0 mph` | `$4.15` | `$5.50` SFO Airport exit; 150% rate >15 mi outside city limits |
| **Chicago** | Chicago BACP | `MILE` | `$3.25` *(incl. 1/9 mi)* | `$2.79/mi` (`$0.31` / 1/9 mi) | `$0.41/min` (`$0.31` / 45s, `$24.80/hr`) | `9.0 mph` *(crossover)* | `$3.25` | `$2.50` Rush Hour (15:30-19:00), `$1.00` Overnight (20:00-06:00), `$4.00` ORD/MDW Airport, `$0.50` e-pay fee |
| **Los Angeles** | LADOT | `MILE` | `$3.10` *(incl. 1/9 mi)* | `$2.97/mi` (`$0.33` / 1/9 mi) | `$0.54/min` (`$0.33` / 37s, `$32.11/hr`) | `10.8 mph` *(crossover)* | `$3.10` | `$4.00` LAX origin surcharge (`$16.50` LAX min + `$4.00`) |
| **Boston** | BPD Hackney Unit | `MILE` | `$2.60` *(incl. 1/7 mi)* | `$2.80/mi` (`$0.40` / 1/7 mi) | `$0.47/min` (`$28.00/hr`) | `10.0 mph` *(crossover)* | `$2.60` | `$2.75` Logan Airport / North Shore toll supplement |
| **Washington, D.C.** | DC DFHV | `MILE` | `$4.00` *(incl. 1/8 mi)* | `$2.56/mi` | `$0.42/min` (`$25.00/hr`) | `10.0 mph` | `$4.00` | `$0.50` passenger surcharge, `$1.00` extra passenger, `$4.00` DCA stand |
| **Seattle** | Seattle / King County | `MILE` | `$2.60` *(incl. 1/9 mi)* | `$2.70/mi` (`$0.30` / 1/9 mi) | `$0.50/min` (`$30.00/hr`) | `11.0 mph` | `$2.60` | `$0.50` extra passenger (>2 riders) |
| **Las Vegas** | Nevada Taxicab Authority | `MILE` | `$5.25` *(incl. 1/8-1/9 mi)* | `$2.96/mi` | `$0.54/min` (`$32.40/hr`) | `10.9 mph` *(crossover)* | `$5.25` | `3%` NV state excise tax, `$2.40` LAS airport pickup, `$3.00` card fee |
| **Miami** | Miami-Dade DTPW | `MILE` | `$2.95` *(incl. 1/6 mi)* | `$3.30/mi` after 1 mi (`$5.10` 1st mi) | `$0.40/min` (`$24.00/hr`) | `7.3 mph` (`11.7 km/h`) | `$2.95` | `$2.00` MIA / PortMiami origin (`$15.00` MIA min) |
| **London** | TfL (Tariff 1, eff. Apr 25, 2026) | `KM` | `£4.40` *(incl. 155.8 m / 33.6 s)* | `£2.57/km` (`20p` / 77.9 m) | `£0.71/min` (`20p` / 16.8 s, `£42.86/hr`) | `16.7 km/h` (`10.4 mph`) | `£4.40` | Higher Tariff 2 (evenings/weekends) and Tariff 3 (22:00-05:00 & holidays); higher rate past 9.58 km (~6 mi) |
| **Tokyo** | Kanto Transport Bureau (23 Wards, eff. Apr 20, 2026) | `KM` | `¥500` *(incl. first 1.0 km)* | `¥431/km` (`¥100` / 232 m) | `¥70.59/min` (`¥100` / 85 s, `¥4,235/hr`) | `10.0 km/h` | `¥500` | `20%` late-night/early-morning surcharge (22:00-05:00) |
| **Paris** | Prefecture de Police (Tariff A, 2026) | `KM` | `€4.48` | `€1.27/km` (Tariff A daytime) | `€0.68/min` (`€41.06/hr`) | `32.0 km/h` *(crossover)* | `€8.00` | Tariff B nights/Sundays (`~€1.63/km`, `€51.50/hr`); flat CDG/Orly airport rates |
| **Toronto** | City of Toronto (Ch. 546) | `KM` | `CA$3.25` *(incl. 143 m)* | `CA$1.75/km` (`$0.25` / 143 m) | `CA$0.52/min` (`$0.25` / 29 s, `$31.03/hr`) | `17.7 km/h` *(crossover)* | `CA$4.25` | `CA$1.00` mandatory per-trip fuel surcharge; `CA$2.00` >4 passengers |

## Official Regulator Sources

1. **New York City:** NYC Taxi & Limousine Commission (TLC) - `https://www.nyc.gov/site/tlc/passengers/taxi-fare.page`
2. **San Francisco:** San Francisco Municipal Transportation Agency (SFMTA) - `https://www.sfmta.com/getting-around/taxi/taxi-rates`
3. **Chicago:** Chicago Department of Business Affairs and Consumer Protection (BACP) - `https://www.chicago.gov/city/en/depts/bacp/supp_info/2012_passenger_information.html`
4. **Los Angeles:** Los Angeles Department of Transportation (LADOT) - `https://ladot.lacity.gov/`
5. **Boston:** Boston Police Department Hackney Carriage Unit - `https://www.boston.gov/departments/police/how-taxi-fares-work`
6. **Washington, D.C.:** Department of For-Hire Vehicles (DFHV) - `https://dfhv.dc.gov/page/taxicab-fares`
7. **Seattle:** King County / City of Seattle Regional Taxicab Rates - `https://kingcounty.gov/en/dept/executive-services/licenses-permits-registrations/for-hire-transportation`
8. **Las Vegas:** Nevada Taxicab Authority - `https://taxi.nv.gov/`
9. **Miami:** Miami-Dade County DTPW / Miami International Airport Taxi Rates - `https://www.miami-airport.com/taxicabs.asp`
10. **London:** Transport for London (TfL) Taxi Fares - `https://tfl.gov.uk/modes/taxis-and-minicabs/taxi-fares`
11. **Tokyo:** Tokyo Hire-Taxi Association - `https://www.taxi-tokyo.or.jp/`
12. **Paris:** Service-Public.fr Taxi Tariffs - `https://www.service-public.gouv.fr/`
13. **Toronto:** City of Toronto Municipal Code Chapter 546 - `https://www.toronto.ca/`

## Wave 5 (`W5.7`) Fare-Model Gaps Identified

When upgrading the data model in Wave 5, consider only the gaps that materially affect accuracy across the cities above:

1. **Included initial distance in flag drop:** Most cities include `1/9` to `1/5` mile in the flag drop (`Tokyo` includes a full `1.0 km`). Today's `FareCalculator` bills distance from `0 m`, which over-estimates short rides by roughly 1 distance increment (and by ~¥431 in Tokyo). Adding an optional `includedInitialDistanceMeters: Double = 0.0` column cleanly fixes all 12 affected cities.
2. **Time-of-day tariff tiers:** London (Tariffs 1/2/3) and Paris (Tariffs A/B/C) vary both per-km and waiting rates by time/day, whereas NYC, Chicago, and Tokyo use flat or percentage surcharges on top of a single base tariff.
3. **Distance-tiered rates:** Miami (`$5.10/mi` for mile 1, `$3.30/mi` afterward) and London (higher rate beyond `9.58 km` / `~6 mi`) change distance rate past a threshold.
4. **Optional vs. mandatory surcharges:** Mandatory per-trip fees (NYC `$1.00` Improvement + `$0.50` MTA, Toronto `$1.00` fuel, DC `$0.50` passenger, Las Vegas `3%` excise tax) apply automatically; airport/zone/extra-passenger fees should be toggleable by the rider rather than always-on.
