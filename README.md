# Behind the Dot

**Live: https://behind-the-dot.robinzhongsh2.workers.dev**

Every dot on a model monitoring chart is a handful of patients. This dashboard knows how many, and only calls a dot an alarm if that many patients could not have produced it by chance.

![Four charts of a year in which nothing changes. With a band of two standard errors of the validation value, 152 of 208 dots are red](docs/uat/01-narrow-band.png)

Nothing changes in the year above. The same model scores patients of the same hospital from January to December. A band of ±2 standard errors around the validation value still calls 152 of 208 dots an alarm. With limits counted from the patients behind each dot it is none.

## What it does

- **Charts.** Precision, recall, AUC and alert rate of a sepsis model, week by week, for four versions of a year: nothing changes, patients come from a new hospital, lab results stop arriving, or temperatures arrive in Fahrenheit.
- **The patients.** Click a dot to see who is behind it, who was caught and who was missed, and what the model said about each of them hour by hour.
- **Any day of the year.** Move the slider and the charts show only what was known on that day. Patients whose outcome is still open are left out and counted, and a week is not judged until seven days after it ended. The alert rate needs no outcomes and only waits two.
- **Try an alert.** Choose a rule and the server plays 300 years with it. You see how often it would be wrong when nothing changes and how fast it finds three things that do go wrong, before anybody gets paged.

## What came out

2,000 replayed years, 160 admissions a week, 208 dots a year. Times count from the change until the alarm can be seen, with the days a dot waits for its late outcomes.

| Rule | False alarms a year | New hospital seen within 4 weeks | Missing labs seen within 4 weeks |
| --- | --- | --- | --- |
| ±2 SE of the validation value | 146 | 100% | 100% |
| ±2 SD between validation weeks | 13 | 100% | 85% |
| ±3 SD between validation weeks | 1.7 | 92% | 40% |
| Patients behind the dot, set for 2 a year | 1.5 | 98% | 40% |

- **The first band is an easy mistake.** A bootstrap of the validation set reports the standard error as a standard deviation. It says how well 4,000 patients pin down the value and nothing about a week with 14 cases of sepsis.
- **Three SD between weeks is about as good, if somebody keeps measuring it.** Keep a band from a hospital with 160 admissions a week for a unit with 40 and it gives 38 false alarms a year. Measured again at 40 it gives 1.2, and the limits that count patients give 1.4 without a second look. With so few patients both find the new hospital within four weeks in only about a third of the years.
- **Recall matters most and is slow to notice.** At the new hospital it falls from 56% to 38%, and its chart needs a median of 9 weeks to raise an alarm. The alert rate has 160 patients a week to go by and not 14, does not have to wait for outcomes, and raises one after 9 days.
- **Last week usually looks worse than it was.** On Monday morning last week's precision reads 22% for weeks that end up at 28%, and 17% if open patients count as healthy. After two days only 2% of the patients are still open, but they are 15% of the ones with sepsis.

The [findings page](https://behind-the-dot.robinzhongsh2.workers.dev/findings) has the rest, and it reads its numbers from [`data/study.json`](data/study.json).

## How it works

```
React, MUI, TanStack Query ──▶ Worker (cache, first screens) ──▶ Spring Boot ──▶ Postgres
                                     openapi.yaml is the contract for both sides
```

| Where | What |
| --- | --- |
| [`api/openapi.yaml`](api/openapi.yaml) | The contract. The Java interfaces and the TypeScript types are both generated from it |
| [`api/src/main/resources/db`](api/src/main/resources/db) | The schema as Liquibase changes. `outcome.known_at` is what makes "as it looked on that day" possible |
| [`Stays.java`](api/src/main/java/dev/robinzhong/dot/data/Stays.java) | The queries in jOOQ, including the AUC from ranks |
| [`engine/`](api/src/main/java/dev/robinzhong/dot/engine) | The limits, the rules and the replays, in plain Java without Spring. The dashboard, the try-out and the study all use this code |
| [`web/`](web) | The page. The [Storybook](https://behind-the-dot.robinzhongsh2.workers.dev/storybook/) shows its parts in every state |
| [`ml/`](ml) | Trains the model and writes `data/` |
| [`edge/`](edge) | The Worker that serves the page and wakes the container |

**The limits.** Say the model caught 210 of 350 septic patients in the validation set and this week there are 14. How many could it catch if it is still the same model? That is a beta-binomial distribution, and the limits are its outer ends. It counts both kinds of chance, that of 14 patients and that of the validation set. You choose how many false alarms a year you can live with, and that number is shared out over all dots. The AUC has no hits to count and uses DeLong's variance.

**The server sleeps** when nobody is there and needs some seconds to wake up. The first screens were recorded from the same API when it was deployed, so they are there at once. The header `x-answered-by` says where an answer came from.

## Run it

```bash
docker build -t dot . && docker run --rm -p 8080:8080 dot     # Postgres and the API, with the data loaded
cd web && npm install && npm run dev                          # the page, on http://localhost:5173
```

## How it was tested

- The SQL is checked against a slow count over the raw files that shares no code with it, for every dot of seven combinations of year, day and dot size, and for every single patient behind three dots.
- The limits agree with SciPy on 60 random cases, the AUC with a count of all pairs, and its variance with 4,000 random draws.
- API tests run on a real Postgres with Testcontainers, and every answer is also checked against `openapi.yaml`.
- The sentences on the findings page have tests, so a new study cannot leave them wrong.
- I broke the Java code in 17 places, one at a time, to see whether the tests notice. They caught all of them. The first version of the tests missed most.
- Playwright walks through the page in Chrome, in Safari and at phone size, with axe looking for accessibility problems. The same run works against the live page, `cd web && E2E_URL=https://behind-the-dot.robinzhongsh2.workers.dev npx playwright test`. Pictures are in [`docs/uat`](docs/uat).

```bash
cd api && ./gradlew test                        # needs Docker and Java 21
cd web && npm install && npm test
cd web && npx playwright install chromium webkit && npx vite build && (npx vite preview --port 4173 & npx playwright test)   # needs the API on port 8080
cd api && ./gradlew study                       # plays the 2,000 years again, in about 15 seconds
```

To start from the recordings, download the two training sets of the PhysioNet Challenge and unpack them into one folder and run these in `ml/`.

```bash
uv run python load.py <folder with training_setA and training_setB> <folder for tables>
uv run python train.py <folder for tables>
uv run python export.py <folder for tables> ../data
```

## What this does not show

- The calendar is invented. In a real year patients differ between seasons and units, and that alone will raise more alarms than here.
- The model is my own small one, and I picked its threshold by hand on the validation set. Its AUC is 0.80 at the first hospital and 0.70 at the second. Another model has other numbers.
- An alert counts as a catch however early it came, and some came days before the sepsis.
- For 11% of the septic patients at the first hospital and 20% at the second, sepsis was already near when the recording began. They are hard to catch and make part of the difference. Without them recall falls from 60% to 45%.
- For patients with sepsis the recording ends about three hours after it begins, so when they really left is not known. In a real hospital outcomes also come from billing codes and take longer.
- The limits for the AUC are an approximation, and that chart takes more than its quarter of the false alarms.
- The idea came from public screenshots of a hospital monitoring product. I have not used it and don't know how it sets its bands.

## The data

40,336 anonymous ICU stays from two hospital systems, the public part of the [PhysioNet/Computing in Cardiology Challenge 2019](https://doi.org/10.13026/v64v-d857) by Reyna and others, under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). `data/` holds what is derived from them. Not for clinical use.
