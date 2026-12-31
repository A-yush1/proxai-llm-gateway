# 2,000 requests, 35% of them word-for-word repeats

| | No cache | Exact cache | Exact + semantic |
|---|---:|---:|---:|
| Requests accepted | 1,996 | 1,996 | 1,996 |
| Provider calls | 1,996 | 1,305 | 1,118 |
| **Calls avoided** | **0.0%** | **34.6%** | **44.0%** |
| – the same words (exact hits) | 0 | 656 | 614 |
| – the same words, at the same moment (merged) | 0 | 35 | 33 |
| – other words (semantic hits) | 0 | 0 | 231 |
| Semantic hits with an answer to another topic | 0 | 0 | 16 |
| Cost | $0.0923 | $0.0603 | $0.0517 |
| Time of an exact hit, p50 / p95 | – | 9 ms / 12 ms | 9 ms / 12 ms |
| Time of a semantic hit, p50 / p95 | – | – | 80 ms / 112 ms |
| Time of both kinds of hits, p50 / p95 | – | 9 ms / 12 ms | 9 ms / 90 ms |
| Time of a provider call, p50 / p95 | 4.24 s / 4.26 s | 4.25 s / 4.27 s | 4.25 s / 4.28 s |
| Time to its first word, p50 / p95 | 542 ms / 557 ms | 545 ms / 570 ms | 546 ms / 571 ms |
| Failed | 0 | 0 | 0 |
