# Benchmark

Does the cache really save calls, how fast is it, and how often is it wrong?

## The test, decided before the first run

**The situation:** the support chat of a bank. 2,000 requests, 5 per second, from 20 apps.

| Decision | Value | Why |
|---|---|---|
| Questions | 2,000 from [banking77](https://github.com/PolyAI-LDN/task-specific-datasets) by PolyAI (CC BY 4.0), chosen at random, no two alike | Real customers of a bank wrote them. None of these 2,000 was used to choose a limit, and the makers of our two models do not list the collection as training data |
| New texts | 65% | The rest of the traffic. Some of them ask in new words what somebody has asked before. How many, nobody has chosen: it is simply how these customers wrote |
| Word-for-word repeats | 35% | In the logs of two search engines, [30 to 40% of the queries](https://www.microsoft.com/en-us/research/wp-content/uploads/2002/06/infocom02.pdf) were repeats |
| Second run | 18% repeats | [One company](https://venturebeat.com/orchestration/why-your-llm-bill-is-exploding-and-how-semantic-caching-can-cut-it-by-73) found this share in 100,000 questions to its LLM. It shows how much the result depends on the traffic |
| Which question is repeated? | A random earlier request | So popular questions become more popular, as in real life |
| Provider | The fake one: first word after 0.5 s, then 25 words per second, 90 words per answer | **A setting, not a measurement.** It makes a provider call about 4 s long |
| A hit is wrong when | the answer was made for a question about another topic | banking77 has a label for each question: one of 77 topics |

**Three set-ups with exactly the same traffic:** no cache, exact cache only, exact and semantic cache.

## Run it

Start everything with `start.cmd`, create an account in the dashboard, then in a second terminal:

```powershell
docker compose run --rm benchmark
docker compose run --rm benchmark 2000 0.18
```

It asks for your login and takes about 25 minutes. For a quick try, use `docker compose run --rm benchmark 100`.
The results are written to `benchmark/results/`. In the dashboard, choose one of the projects named "Benchmark" to see them on the page Overview.

## What changed after the first run

The test itself did not change. The program did, three times:

1. **The first run saved 67% of the calls, but one of four semantic hits belonged to another topic.** The limit of the low zone was 0.45. I chose a stricter one with 3,000 *other* questions ([replay.py](../ai-service/replay.py)): 0.87.
2. **A run with 18% repeats failed**, because the AI service could only handle 6 new questions per second. Now it handles about 10 on battery, and 20 when the laptop is connected to power.
3. **Semantic hits took too long**: 175 ms on power, 323 ms on battery. Most of it was waiting, not work. Now it is 80 ms. All decisions of the cache stayed the same.

## Results

| File | What it is |
|---|---|
| [results-2000-35.md](results/results-2000-35.md) | Today's program, 35% repeats |
| [results-2000-50.md](results/results-2000-50.md) | Today's program, 50% repeats. Use only its counts, not its times: the AI service still remembered some scores of the run before, so its semantic hits look too fast |
| [results-2000-60.md](results/results-2000-60.md) | Today's program, 60% repeats |
| [before-stage-20.md](results/before-stage-20.md) | 35% repeats, before hits became faster, on battery. The semantic hits were the same as in today's list |
| [first-run-low-0.45.md](results/first-run-low-0.45.md) | The first run, with too many wrong hits |

With 18% repeats, I could only calculate the result so far, with the same traffic and the same decision code: 17.6% saved by the exact cache, 30.9% by both.

Each other file has a list of all semantic hits beside it (`…-semantic-hits.csv`), so you can judge them yourself.
