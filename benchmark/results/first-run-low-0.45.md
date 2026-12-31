# The first run (low zone up to 0.45): 2,000 requests, 35% of them word-for-word repeats

| | No cache | Exact cache | Exact + semantic |
|---|---:|---:|---:|
| Requests accepted | 1,996 | 1,996 | 1,996 |
| Provider calls | 1,996 | 1,305 | 659 |
| **Calls avoided** | **0.0%** | **34.6%** | **67.0%** |
| – the same words (exact hits) | 0 | 656 | 460 |
| – the same words, at the same moment (merged) | 0 | 35 | 30 |
| – other words (semantic hits) | 0 | 0 | 847 |
| Semantic hits with an answer to another topic | 0 | 0 | 209 |
| Cost | $0.0923 | $0.0603 | $0.0305 |
| Time of an exact hit, p50 / p95 | – | 11 ms / 21 ms | 11 ms / 25 ms |
| Time of a semantic hit, p50 / p95 | – | – | 186 ms / 382 ms |
| Time of a provider call, p50 / p95 | 4.31 s / 4.40 s | 4.33 s / 4.41 s | 4.46 s / 4.72 s |
| Time to its first word, p50 / p95 | 578 ms / 634 ms | 596 ms / 656 ms | 705 ms / 949 ms |
| Failed | 0 | 0 | 0 |
