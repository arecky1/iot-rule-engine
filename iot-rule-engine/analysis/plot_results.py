"""Charts and thesis tables from one JMH result file (EngineBenchmark).

Usage: python analysis/plot_results.py [results/engine-results.csv]
Without an argument the newest results/engine-results*.csv is used.
Output: results/analysis-<csv name>/ (figures 15.5 cm wide, tables in Polish, summary.txt)
"""
import math
import sys
from pathlib import Path

import matplotlib.pyplot as plt
import pandas as pd
from matplotlib.lines import Line2D
from matplotlib.ticker import FuncFormatter, NullFormatter

ROOT = Path(__file__).resolve().parent.parent
if len(sys.argv) > 1:
    src = Path(sys.argv[1])
else:
    found = sorted((ROOT / "results").glob("engine-results*.csv"), key=lambda p: p.stat().st_mtime)
    src = found[-1] if found else sys.exit("No results/engine-results*.csv found")
if not src.exists():
    sys.exit(f"CSV file not found: {src.resolve()}")
out = src.parent / f"analysis-{src.stem}"
out.mkdir(exist_ok=True)
print(f"Input:  {src.resolve()}\nOutput: {out}")

ENGINES = {"custom": "Silnik autorski", "drools": "Drools"}
COLORS = {"custom": "#1f77b4", "drools": "#d62728"}
PCTS = {"0.50": "p50", "0.95": "p95", "0.99": "p99", "0.999": "p99,9"}
STYLES = {"0.50": "-", "0.95": "-.", "0.99": "--", "0.999": ":"}
WIDTH = 15.5 / 2.54  # A4 minus 2.5 cm margins and 0.5 cm binding, in inches

plt.rcParams.update({
    "font.family": "serif", "font.serif": ["Times New Roman", "Liberation Serif", "DejaVu Serif"],
    "font.size": 10, "legend.fontsize": 9, "legend.title_fontsize": 9,
    "xtick.labelsize": 9, "ytick.labelsize": 9,
})
comma = FuncFormatter(lambda v, _: f"{v:g}".replace(".", ","))


def pl(value, digits=0):
    """Polish number format: decimal comma, non-breaking space as thousands separator."""
    return f"{value:,.{digits}f}".replace(",", "\u00a0").replace(".", ",")


def events_per_s(us):
    return pl(float(f"{1e6 / us:.3g}"))  # three significant digits


def save_table(rows, name):
    pd.DataFrame(rows).to_csv(out / name, sep=";", index=False, encoding="utf-8-sig")


def finish(fig, ax, name):
    ax.set_xscale("log")
    ax.set_yscale("log")
    ax.set_xticks(rules)
    ax.set_xlabel("Liczba reguł")
    for axis in (ax.xaxis, ax.yaxis):
        axis.set_major_formatter(comma)
        axis.set_minor_formatter(NullFormatter())
    ax.grid(True, which="both", alpha=0.3)
    fig.tight_layout()
    fig.savefig(out / f"{name}.png", dpi=300)
    fig.savefig(out / f"{name}.pdf")


def crossover(ratio):
    """Rule count where the Drools/custom ratio crosses 1 (log-log interpolation)."""
    pts = list(ratio.items())
    for (a, ra), (b, rb) in zip(pts, pts[1:]):
        if (ra - 1) * (rb - 1) < 0:
            t = math.log(ra) / (math.log(ra) - math.log(rb))
            return math.exp(math.log(a) + t * (math.log(b) - math.log(a)))
    return None


# ------------------------------------------------------------------ data
df = pd.read_csv(src, dtype=str)
df.columns = [c.strip() for c in df.columns]
err_col = next(c for c in df.columns if c.startswith("Score Error"))
num = lambda s: pd.to_numeric(s.str.replace(",", ".", regex=False), errors="coerce")
df["score"], df["err"] = num(df["Score"]), num(df[err_col])
df["rules"], df["engine"] = df["Param: ruleCount"].astype(int), df["Param: engine"]
df["metric"] = df["Benchmark"].str.split(":", n=1).str[1]  # empty for the main result, e.g. "p0.95"

avg = df[(df["Mode"] == "avgt") & df["metric"].isna()]
mean = avg.pivot(index="rules", columns="engine", values="score")
err = avg.pivot(index="rules", columns="engine", values="err").fillna(0)
if not set(ENGINES) <= set(mean.columns):
    sys.exit(f"CSV must contain results for {list(ENGINES)}, found {list(mean.columns)}")
rules = list(mean.index)
ratio = mean["drools"] / mean["custom"]

pct = (df[(df["Mode"] == "sample") & df["metric"].str.match(r"p\d\.\d+$", na=False)]
       .assign(p=lambda d: d["metric"].str[1:])
       .pivot_table(index=["engine", "rules"], columns="p", values="score"))
pcts = [p for p in PCTS if p in pct.columns]
if len(pcts) < len(PCTS):
    print(f"WARNING: missing percentiles: {[p for p in PCTS if p not in pcts]}")

# ---------------------------------------------------------------- tables
save_table([{
    "Liczba reguł": pl(r),
    "Silnik autorski [µs]": pl(mean.loc[r, "custom"], 3),
    "Drools [µs]": pl(mean.loc[r, "drools"], 3),
    "Drools / silnik autorski": pl(ratio[r], 2),
    "Silnik autorski [zd./s]": events_per_s(mean.loc[r, "custom"]),
    "Drools [zd./s]": events_per_s(mean.loc[r, "drools"]),
} for r in rules], "tab_czas_ewaluacji.csv")

save_table([{
    "Liczba reguł": pl(r), "Silnik": name,
    **{f"{PCTS[p]} [µs]": pl(pct.loc[(e, r), p], 3) for p in pcts},
} for r in rules for e, name in ENGINES.items()], "tab_percentyle.csv")

# --------------------------------------------------------------- summary
top, lo = rules[-1], rules[-1] // 10
lines = [
    f"Plik: {src.name}",
    f"Próbek na konfigurację: {sorted(avg['Samples'].astype(int).unique())}",
    "Słupki błędów: przedział ufności JMH 99,9% z jednego przebiegu (bez zmienności między uruchomieniami).",
    f"Iloraz Drools / silnik autorski dla {top} reguł: {ratio[top]:.2f}",
]
if lo in rules:
    slope = {e: math.log(mean.loc[top, e] / mean.loc[lo, e]) / math.log(top / lo) for e in ENGINES}
    lines.append(f"Wykładnik wzrostu czasu między {lo} a {top} reguł: "
                 + ", ".join(f"{ENGINES[e]} {slope[e]:.2f}" for e in ENGINES))
cross = crossover(ratio)
lines.append(f"Szacowany punkt przecięcia czasów: ok. {cross:.0f} reguł (interpolacja, nie wynik pomiaru)"
             if cross else "Czasy obu silników nie przecinają się w badanym zakresie.")
(out / "summary.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
print("\n".join(lines))

# --------------------------------------------------------------- figures
fig, ax = plt.subplots(figsize=(WIDTH, 3.6))
for e, name in ENGINES.items():
    ax.errorbar(rules, mean[e], yerr=err[e], marker="o", capsize=3, color=COLORS[e], label=name)
ax.set_ylabel("Średni czas ewaluacji zdarzenia [µs]")
ax.legend()
finish(fig, ax, "time_vs_rules")

if pcts:
    fig, ax = plt.subplots(figsize=(WIDTH, 4.2))
    for e in ENGINES:
        for p in pcts:
            s = pct.loc[e][p]
            ax.plot(s.index, s.values, marker="o", markersize=4, linestyle=STYLES[p], color=COLORS[e])
    ax.set_ylabel("Czas ewaluacji zdarzenia [µs]")
    engines_legend = ax.legend(title="Silnik", loc="upper left", handles=[
        Line2D([0], [0], color=COLORS[e], marker="o", markersize=4, label=n) for e, n in ENGINES.items()])
    ax.add_artist(engines_legend)
    ax.legend(title="Percentyl", loc="lower right", handles=[
        Line2D([0], [0], color="black", linestyle=STYLES[p], label=PCTS[p]) for p in pcts])
    finish(fig, ax, "percentiles_vs_rules")

print(f"\nSaved to {out}")