# 2,000 requests, 60% of them word-for-word repeats

| | No cache | Exact cache | Exact + semantic |
|---|---:|---:|---:|
| Requests accepted | 1,999 | 1,999 | 1,999 |
| Provider calls | 1,999 | 812 | 733 |
| **Calls avoided** | **0.0%** | **59.4%** | **63.3%** |
| – the same words (exact hits) | 0 | 1,159 | 1,132 |
| – the same words, at the same moment (merged) | 0 | 28 | 28 |
| – other words (semantic hits) | 0 | 0 | 106 |
| Semantic hits with an answer to another topic | 0 | 0 | 8 |
| Cost | $0.0925 | $0.0375 | $0.0339 |
| Time of an exact hit, p50 / p95 | – | 9 ms / 12 ms | 9 ms / 12 ms |
| Time of a semantic hit, p50 / p95 | – | – | 65 ms / 101 ms |
| Time of both kinds of hits, p50 / p95 | – | 9 ms / 12 ms | 9 ms / 64 ms |
| Time of a provider call, p50 / p95 | 4.23 s / 4.26 s | 4.24 s / 4.27 s | 4.24 s / 4.27 s |
| Time to its first word, p50 / p95 | 536 ms / 553 ms | 534 ms / 551 ms | 536 ms / 552 ms |
| Failed | 0 | 0 | 0 |
