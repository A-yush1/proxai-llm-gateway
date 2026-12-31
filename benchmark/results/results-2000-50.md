# 2,000 requests, 50% of them word-for-word repeats

| | No cache | Exact cache | Exact + semantic |
|---|---:|---:|---:|
| Requests accepted | 1,997 | 1,997 | 1,997 |
| Provider calls | 1,997 | 1,034 | 916 |
| **Calls avoided** | **0.0%** | **48.2%** | **54.1%** |
| – the same words (exact hits) | 0 | 929 | 873 |
| – the same words, at the same moment (merged) | 0 | 34 | 32 |
| – other words (semantic hits) | 0 | 0 | 176 |
| Semantic hits with an answer to another topic | 0 | 0 | 16 |
| Cost | $0.0924 | $0.0478 | $0.0423 |
| Time of an exact hit, p50 / p95 | – | 8 ms / 12 ms | 8 ms / 12 ms |
| Time of a semantic hit, p50 / p95 | – | – | 34 ms / 56 ms |
| Time of both kinds of hits, p50 / p95 | – | 8 ms / 12 ms | 9 ms / 37 ms |
| Time of a provider call, p50 / p95 | 4.24 s / 4.26 s | 4.24 s / 4.27 s | 4.25 s / 4.27 s |
| Time to its first word, p50 / p95 | 537 ms / 554 ms | 542 ms / 567 ms | 546 ms / 566 ms |
| Failed | 0 | 0 | 0 |
