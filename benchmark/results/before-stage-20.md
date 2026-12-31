# Before the speed-up of Stage 20, on battery: 2,000 requests, 35% of them word-for-word repeats

| | No cache | Exact cache | Exact + semantic |
|---|---:|---:|---:|
| Requests accepted | 1,996 | 1,996 | 1,996 |
| Provider calls | 1,996 | 1,305 | 1,118 |
| **Calls avoided** | **0.0%** | **34.6%** | **44.0%** |
| – the same words (exact hits) | 0 | 656 | 613 |
| – the same words, at the same moment (merged) | 0 | 35 | 34 |
| – other words (semantic hits) | 0 | 0 | 231 |
| Semantic hits with an answer to another topic | 0 | 0 | 16 |
| Cost | $0.0923 | $0.0603 | $0.0517 |
| Time of an exact hit, p50 / p95 | – | 20 ms / 87 ms | 18 ms / 51 ms |
| Time of a semantic hit, p50 / p95 | – | – | 323 ms / 993 ms |
| Time of both kinds of hits, p50 / p95 | – | 20 ms / 87 ms | 22 ms / 594 ms |
| Time of a provider call, p50 / p95 | 4.34 s / 4.56 s | 4.43 s / 5.00 s | 4.43 s / 4.90 s |
| Time to its first word, p50 / p95 | 592 ms / 705 ms | 646 ms / 965 ms | 658 ms / 932 ms |
| Failed | 0 | 0 | 0 |
