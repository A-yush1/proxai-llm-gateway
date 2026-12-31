# ProxAI

**The complete LLM gateway for your apps.** They talk to one address. ProxAI passes their questions to OpenAI, Anthropic or DeepSeek, and takes care of costs, failures, personal data and access on the way.

![Left: the HR assistant of a company answers a question. Right: ProxAI shows the way of this question, step by step](docs/images/demo.png)

*Left: a company's HR assistant, which uses ProxAI. Right: the ProxAI console. The same request number stands in both windows.*

## What it does

- **Connects to three providers through one API.** An app uses OpenAI's own library and changes only the address and the key.
- **Keeps working when a provider fails**: timeout, retry, failover from OpenAI to Anthropic to DeepSeek, and a circuit breaker.
- **Answers repeated questions from a cache**, also when they are asked in other words. For unclear cases, a second model decides whether two questions really mean the same.
- **Pays only once** when many equal requests arrive at the same moment (distributed lock in Redis).
- **Hides personal data** before a question leaves and before anything is saved: emails, phone numbers, cards, Aadhaar, PAN.
- **Blocks prompt injections**: texts that try to give the model new rules.
- **Streams** answers word by word, and hangs up at the provider when the user leaves.
- **Separates customers**: projects, owners and members, API keys, a rate limit for each key.
- **Shows what happened**: every request leaves a journey with the time of each step, its cost and what was saved. Live, for each app, in light and dark.

With it comes a **company app**: an HR assistant that answers from a handbook and shows the exact rule (RAG). It uses OpenAI's own library and knows only the address and an API key of ProxAI.

## Screens

| | |
|---|---|
| ![Start page: all features, and the way in](docs/images/start.png) | ![Get started: from the API key to the first request](docs/images/get-started.png) |
| **Start page**: all features, and the way in | **Get started**: from the API key to the first request |
| ![Requests: every request with the time of each step](docs/images/requests.png) | ![Playground: the same question in other words, answered from the cache](docs/images/playground.png) |
| **Requests**: every request with the time of each step | **Playground**: the same question in other words, answered from the cache |
| ![50 at once: with the lock, 50 equal requests cost one provider call](docs/images/lab-50-at-once.png) | ![A provider fails: Anthropic answers instead, and the breaker opens](docs/images/lab-provider-fails.png) |
| **50 at once**: with the lock, 50 equal requests cost one provider call | **A provider fails**: Anthropic answers instead, and the breaker opens |
| ![Same meaning? Two similar questions that must not share an answer](docs/images/lab-same-meaning.png) | ![Safe to send? What a provider would see](docs/images/lab-safe-to-send.png) |
| **Same meaning?** Two similar questions that must not share an answer | **Safe to send?** What a provider would see |
| ![Company app: the answer and the rule behind it](docs/images/company-answer.png) | ![An attack is blocked before it reaches a provider](docs/images/blocked.png) |
| **Company app**: the answer and the rule behind it | **An attack** is blocked before it reaches a provider |

<details>
<summary><b>More screens</b></summary>

| | |
|---|---|
| ![Overview](docs/images/overview.png) | ![Both apps in dark mode](docs/images/demo-dark.png) |
| **Overview** | **Both apps in dark mode** |
| ![Saved answers](docs/images/saved-answers.png) | ![API keys](docs/images/api-keys.png) |
| **Saved answers** | **API keys** |
| ![Members](docs/images/members.png) | ![Setup of the company app](docs/images/company-setup.png) |
| **Members** | **Setup of the company app** |

![How to use: every feature, why it matters, and a button to try it](docs/images/how-to-use.png)

</details>

## How it works

```
 Company app ──┐                                ┌──> OpenAI ──> Anthropic ──> DeepSeek
               v                                │
 Console ───> JAVA GATEWAY ─────────────────────┘
 (Streamlit)   │  key → rate limit → exact cache → lock → (AI service) → provider → save → log
               │
               ├──> Redis        limits, locks, breakers, saved answers
               ├──> PostgreSQL   accounts, projects, keys, request log
               └──> AI SERVICE   (Python) hides personal data, blocks attacks,
                                 finds questions with the same meaning (FAISS)
```

| Folder | What it is |
|---|---|
| `gateway/` | The gateway (Java 21, Spring Boot) |
| `ai-service/` | Language models and the semantic cache (Python, FastAPI) |
| `dashboard/` | The ProxAI console (Python, Streamlit) |
| `company-app/` | The HR assistant, an example of an app that uses ProxAI (Python, Streamlit) |
| `fake-provider/` | Pretends to be OpenAI, Anthropic and DeepSeek. Each one can be told to fail |
| `hosting/` | The web server and the script for a public server |
| `benchmark/` | Replays 2,000 requests and measures what the cache brings |

## Does it work?

2,000 requests with real questions of bank customers, 35% of them word-for-word repeats, 5 per second:

| | No cache | Exact cache only | Exact + semantic cache |
|---|---:|---:|---:|
| Provider calls | 1,996 | 1,305 | 1,118 |
| **Calls avoided** | 0% | 34.6% | **44.0%** |
| Semantic hits with an answer to another topic | – | – | 16 of 231 |
| Time of a hit, typical / slow (p50 / p95) | – | 9 / 12 ms | 9 / 90 ms |
| Time of a provider call, typical | 4.2 s | 4.3 s | 4.3 s |

![The Overview of the console in dark mode, after such a test](docs/images/overview-dark.png)

*The Overview after another run of this test. The numbers differ a little from run to run, because the requests overlap in another way.*

- **It depends on the traffic.** With 50% repeats, 54% of the calls are avoided, with 60% it is 63%. With only 18%, it would be 31% (calculated, not replayed). If every question is new, a cache brings little.
- **The provider is simulated**: its answers take about 4 s, because it writes 90 words at a typical speed. The questions, the cache and the times of the hits are real.
- **Measured on a laptop connected to power.** The same question again takes about 10 ms. The same question in other words takes about 80 ms, because it needs two language models. 98% of all hits took less than 100 ms. On battery, it is slower.

How it was measured, what went wrong at first, and how to repeat it: [benchmark/README.md](benchmark/README.md).

## Run it

You need Docker Desktop (running) and Java 21.

1. Copy `.env.example` to `.env` and change the passwords.
2. In a terminal in this folder, run:

```powershell
.\start.cmd
```

This starts the databases, the fake provider, the AI service, both apps and the gateway. The first time takes a few minutes, because everything is downloaded. Later you can simply double-click `start.cmd`.

3. Open ProxAI at http://localhost:8501, create an account and then a project. Follow the three steps on **Get started** and copy the API key.
4. Open the company app at http://localhost:8502, click **Connect with ProxAI** and paste the key. Ask something, and watch it arrive in ProxAI.
5. The page **How to use** explains every feature and has a button to try it. The half circle at the top right switches between light and dark.

To stop: press Ctrl+C in the terminal, then run `docker compose stop`.
If you see "Port 8080 was already in use", the gateway is still running in another terminal. Stop it there first.

| Address | What it is |
|---|---|
| http://localhost:8501 | The ProxAI console |
| http://localhost:8502 | The company app |
| http://localhost:8080 | Gateway. Apps ask at `/v1/chat/completions` with the header `Authorization: Bearer <API key>`, in OpenAI's format |

## Settings

The settings are in `gateway/src/main/resources/application.yml`. An environment variable can replace one, for example before you run `start.cmd`:

```powershell
$env:RATE_LIMIT_REQUESTS = "5"
```

**Real providers.** Without any setting, the fake provider answers. To use a real one, put its address and your key into `.env`, for example:

```
OPENAI_URL=https://api.openai.com/v1
OPENAI_KEY=<your key>
```

Then remove the providers without a key from the list in `application.yml`, so that the fake ones cannot take over. OpenAI may ask you to verify your organization before some models stream. The code follows the providers' documentation, but it has only been tested with pretended providers so far.

## Host it

- **On a server** with Ubuntu, about 4 GB of memory and the open ports 22, 80 and 443: `.\deploy.cmd user@server key.pem` copies the project there, installs Docker and starts everything with HTTPS. Run it again after a change.
- **From your laptop, for a while:** `.\share.cmd` gives it a public address until you press a key.

Only the web server Caddy can be reached from outside. It passes `/v1` to the gateway, `/company` to the company app and everything else to the console. Create your own account and connect the company app with a key first: the first key counts for all visitors, and later ones only for the visitor who enters them.

Both ways use the fake provider, so strangers cannot spend your money. Tested on a laptop and with a small test server, not yet on a rented one.

## Test it

```powershell
cd gateway
.\mvnw.cmd test                                            # the gateway (needs Docker)
cd ..
docker compose run --rm ai-service python -m unittest      # the AI service
docker compose run --rm dashboard python -m unittest       # the console
docker compose run --rm company-app python -m unittest     # the company app
docker compose run --rm company-app python search_test.py  # how good is its search?
```

On GitHub, `.github/workflows/tests.yml` runs the same tests after every push.

## Known limits and next steps

- **The semantic cache is sometimes wrong**, in about 1 of 100 questions. For medical or legal topics, do not use it: the header `Cache-Control: no-cache` skips it.
- **The injection check knows common attacks in English.** A new kind can pass.
- **One AI service only.** Its search index lives in one process. For more traffic: several copies, each project always on the same one, or a vector database.
- **The hosted version is a demo**: no backups, no alarms, no limit on cost or on wrong passwords. Use it with invented data.

## Credits

The questions in `benchmark/questions.csv` and `ai-service/customer_questions.csv` come from [banking77](https://github.com/PolyAI-LDN/task-specific-datasets) by PolyAI ([paper](https://arxiv.org/abs/2003.04807), licence CC BY 4.0). The two models for the semantic cache are [langcache-embed-v3-small](https://huggingface.co/redis/langcache-embed-v3-small) and [langcache-reranker-v2-mnrl](https://huggingface.co/redis/langcache-reranker-v2-mnrl) by Redis (Apache 2.0). The company app finds its sections with [potion-base-8M](https://huggingface.co/minishlab/potion-base-8M) by Minish (MIT). The fonts are [Hanken Grotesk](https://github.com/marcologous/hanken-grotesk) and [Figtree](https://github.com/erikdkennedy/figtree) (SIL Open Font License).
