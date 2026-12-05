"""Figures (rys_*.pdf) and LaTeX tables (tab_*.tex) for the thesis, averaged over benchmark runs.

Usage: python analysis/plot_results.py <run dir> [<run dir> ...] --out <output dir>
"""
import argparse
import csv
from pathlib import Path

import matplotlib
import matplotlib.pyplot as plt
from matplotlib.ticker import FixedLocator, FuncFormatter, NullFormatter, NullLocator

"""
Wykorzystanie Claude: pomoc w doborze odpowiednich parametrów
"""
matplotlib.rcParams.update({
    "font.family": "serif",
    "font.serif": ["Times New Roman", "Times", "Liberation Serif", "DejaVu Serif"],
    "mathtext.fontset": "stix",
    "font.size": 10, "axes.titlesize": 10, "axes.labelsize": 10,
    "legend.fontsize": 9, "xtick.labelsize": 9, "ytick.labelsize": 9,
    "axes.spines.top": False, "axes.spines.right": False,
    "axes.edgecolor": "#52514e", "axes.linewidth": 0.8,
    "xtick.color": "#52514e", "ytick.color": "#52514e",
    "grid.color": "#e4e3df", "grid.linewidth": 0.6,
    "pdf.fonttype": 42,
})

WIDTH = 15.5 / 2.54  # thesis text width in inches
ENGINES = {"custom": "silnik autorski", "drools-exec": "Drools"}
COLOR = {"custom": "#2a78d6", "drools-exec": "#eb6834"}
MARKER = {"custom": "o", "drools-exec": "s"}
LINE = {"custom": "-", "drools-exec": "--"}

SCENARIOS = {"filter": "filtering", "corr": "correlation", "agg": "aggregation"}
SCENARIO_NAMES = {"filtering": "filtrowanie", "correlation": "korelacja", "aggregation": "agregacja"}
VARIANTS = {
    ("filtering", "0.01"): "1%",
    ("filtering", "0.1"): "10%",
    ("correlation", "2"): "2 warunki",
    ("correlation", "5"): "5 warunków",
    ("aggregation", "-"): "",
}
METRICS = {("", "avgt"): "mean", (":p0.50", "sample"): "p50", (":p0.99", "sample"): "p99",
           (":p0.999", "sample"): "p999", (":gc.alloc.rate.norm", "avgt"): "bytes"}


# ---------- reading ----------

def read_csv(path, delimiter=","):
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter=delimiter))

"""
Claude: pomoc w odpowiednim odczytywaniu danych z pliku .csv
"""
def read_runs(run_dirs):
    times, memory = {}, {}
    for run in run_dirs:
        for folder, scenario in SCENARIOS.items():
            for row in read_csv(run / folder / "results.csv"):
                suffix = row["Benchmark"].split("evaluate", 1)[1]
                metric = METRICS.get((suffix, row["Mode"]))
                if metric:
                    param = row.get("Param: selectivity") or row.get("Param: conditions") or "-"
                    key = (scenario, row["Param: engine"], int(row["Param: ruleCount"]), param)
                    times.setdefault(key, {}).setdefault(metric, []).append(float(row["Score"].replace(",", ".")))
            for row in read_csv(run / folder / "memory.csv", ";"):
                if row["retainedMiB"] in ("OOM", "ERROR"):
                    continue
                key = (row["scenario"], row["engine"], int(row["ruleCount"]), row["parameter"])
                memory.setdefault(key, []).append(float(row["retainedMiB"]))
    stats = {(row["scenario"], int(row["ruleCount"]), row["parameter"]):
             (float(row["triggeredPerEvent"]), float(row["triggeredSharePct"]))
             for row in read_csv(run_dirs[0] / "rule-set-stats.csv", ";")}
    return times, memory, stats


def mean(values):
    return sum(values) / len(values)


def rule_counts(data, scenario, param):
    return sorted({key[2] for key in data if key[0] == scenario and key[3] == param})


# ---------- labels and numbers ----------
"""
Wykorzystanie Claude: pomoc w zamianie oznaczeń na zgodne z polskim standardem
"""
def pl(value, decimals):
    """Polish number for LaTeX: decimal comma, thin space between thousands."""
    return f"{value:,.{decimals}f}".replace(",", "\\,").replace(".", ",")


def fmt_time(value):
    return pl(value, 2 if value < 10 else 1 if value < 100 else 0)


def fmt_ratio(value):
    return pl(value, 2 if value < 10 else 1)


def tick_label(value, _pos=None):
    return f"{value:,.0f}".replace(",", "\u2009") if value >= 1 else f"{value:g}".replace(".", ",")


def tex(text):
    return text.replace("%", "\\%")


def variant_label(scenario, param):
    name, variant = SCENARIO_NAMES[scenario], VARIANTS[(scenario, param)]
    if not variant:
        return name
    return f"{name}, {variant}" if scenario == "correlation" else f"{name} {variant}"


def panel_title(scenario, param):
    if scenario == "filtering":
        return f"selektywność {VARIANTS[(scenario, param)]}"
    return VARIANTS[(scenario, param)]


# ---------- figures ----------

def log_axes(ax, counts):
    ax.set_xscale("log")
    ax.set_yscale("log")
    ax.xaxis.set_major_locator(FixedLocator(counts))
    ax.xaxis.set_major_formatter(FuncFormatter(tick_label))
    ax.xaxis.set_minor_locator(NullLocator())
    ax.yaxis.set_major_formatter(FuncFormatter(tick_label))
    ax.yaxis.set_minor_formatter(NullFormatter())
    ax.grid(True, which="major", axis="y")
    ax.set_xlim(counts[0] / 1.6, counts[-1] * 1.6)
    ax.set_xlabel("liczba reguł")


def time_figure(times, scenario, params, path):
    """Mean time per event; whiskers show the range between runs."""
    fig_width = WIDTH if len(params) > 1 else WIDTH * 0.6
    fig, axes = plt.subplots(1, len(params), figsize=(fig_width, 2.9), squeeze=False, sharey=True)
    for ax, param in zip(axes[0], params):
        counts = rule_counts(times, scenario, param)
        for engine in ENGINES:
            runs = [times[(scenario, engine, n, param)]["mean"] for n in counts]
            centre = [mean(r) for r in runs]
            whiskers = [[c - min(r) for c, r in zip(centre, runs)], [max(r) - c for c, r in zip(centre, runs)]]
            ax.errorbar(counts, centre, yerr=whiskers, color=COLOR[engine], marker=MARKER[engine],
                        markersize=5, linestyle=LINE[engine], linewidth=1.6, capsize=3, elinewidth=1,
                        label=ENGINES[engine], zorder=3)
        log_axes(ax, counts)
        if len(params) > 1:
            ax.set_title(panel_title(scenario, param))
    axes[0][0].set_ylabel("średni czas na zdarzenie [µs]")
    handles, labels = axes[0][0].get_legend_handles_labels()
    fig.legend(handles, labels, loc="upper center", ncol=2, frameon=False, bbox_to_anchor=(0.5, 1.02))
    fig.tight_layout(rect=(0, 0, 1, 0.92))
    fig.savefig(path)
    plt.close(fig)

"""
Wykorzystanie Claude: pomoc w odpowiednim przedstawieniu porównania obu
silników w różnych scenariuszach na jednym wykresie (Rysunek 4.5 w tekście)
"""
def ratio_figure(times, path):
    """Drools time divided by custom engine time; above 1 the custom engine is faster."""
    series = [  # scenario, param, color, line style, label offset
        ("filtering", "0.01", "#1baf7a", "-", 0),
        ("filtering", "0.1", "#1baf7a", "--", -7),
        ("correlation", "2", "#6250d6", "-", 7),
        ("correlation", "5", "#6250d6", "--", 0),
        ("aggregation", "-", "#c98500", "-", 0),
    ]
    fig, ax = plt.subplots(figsize=(WIDTH, 3.4))
    all_counts = set()
    for scenario, param, color, style, dy in series:
        counts = rule_counts(times, scenario, param)
        all_counts.update(counts)
        ratios = [mean(times[(scenario, "drools-exec", n, param)]["mean"])
                  / mean(times[(scenario, "custom", n, param)]["mean"]) for n in counts]
        ax.plot(counts, ratios, color=color, linestyle=style, marker="o", markersize=4, linewidth=1.6)
        ax.annotate(f"{variant_label(scenario, param)}: {pl(ratios[-1], 2)}", (counts[-1], ratios[-1]),
                    xytext=(6, dy), textcoords="offset points", va="center", fontsize=9, color="#0b0b0b")
    counts = sorted(all_counts)
    ax.set_xscale("log")
    ax.set_yscale("log", base=2)
    ax.xaxis.set_major_locator(FixedLocator(counts))
    ax.xaxis.set_major_formatter(FuncFormatter(tick_label))
    ax.xaxis.set_minor_locator(NullLocator())
    ax.yaxis.set_major_locator(FixedLocator([0.25, 0.5, 1, 2, 4, 8, 16]))
    ax.yaxis.set_major_formatter(FuncFormatter(lambda v, _: {0.25: "¼", 0.5: "½"}.get(v, f"{v:g}")))
    ax.yaxis.set_minor_locator(NullLocator())
    ax.set_ylim(0.25, 16)
    ax.set_xlim(counts[0] / 1.5, counts[-1] * 1.4)
    ax.grid(True, axis="y")
    ax.axhline(1, color="#52514e", linewidth=1.1, zorder=1)
    ax.text(counts[0] / 1.4, 14, "↑ szybszy silnik autorski", fontsize=9, color="#52514e", va="top")
    ax.text(counts[0] / 1.4, 0.29, "↓ szybszy Drools", fontsize=9, color="#52514e", va="bottom")
    ax.set_xlabel("liczba reguł")
    ax.set_ylabel("czas Drools / czas silnika autorskiego")
    fig.tight_layout(rect=(0, 0, 0.78, 1))
    fig.savefig(path)
    plt.close(fig)


def memory_figure(memory, path, rules=5000):
    fig, ax = plt.subplots(figsize=(WIDTH, 3.0))
    width = 0.36
    for i, (scenario, param) in enumerate(VARIANTS):
        for j, engine in enumerate(ENGINES):
            value = mean(memory[(scenario, engine, rules, param)])
            x = i + (j - 0.5) * (width + 0.04)
            ax.bar(x, value, width, color=COLOR[engine], hatch=None if engine == "custom" else "///",
                   edgecolor="white", linewidth=0.5, label=ENGINES[engine] if i == 0 else None, zorder=3)
            ax.text(x, value * 1.12, tick_label(round(value)), ha="center", va="bottom", fontsize=8,
                    color="#0b0b0b")
    ax.set_yscale("log")
    ax.yaxis.set_major_formatter(FuncFormatter(tick_label))
    ax.yaxis.set_minor_formatter(NullFormatter())
    ax.set_ylim(5, 6000)
    labels = [variant_label(s, p).replace(", ", " ").replace(" ", "\n", 1) for s, p in VARIANTS]
    ax.set_xticks(range(len(VARIANTS)), labels)
    ax.tick_params(axis="x", length=0)
    ax.grid(True, axis="y")
    ax.set_ylabel("zajęta sterta [MiB]")
    ax.legend(loc="upper left", frameon=False, ncol=2)
    fig.tight_layout()
    fig.savefig(path)
    plt.close(fig)


# ---------- tables ----------

def write_table(path, caption, label, columns, header, body):
    lines = ["\\begin{table}[htbp]", "\\centering", "\\footnotesize", "\\captionsetup{font=footnotesize}",
             f"\\caption{{{caption} (opracowanie własne)}}", f"\\label{{{label}}}",
             f"\\begin{{tabular}}{{{columns}}}", "\\toprule", *header, "\\midrule", *body,
             "\\bottomrule", "\\end{tabular}", "\\end{table}", ""]
    path.write_text("\n".join(lines), encoding="utf-8")


def time_table(times, scenario, params, caption, label, path):
    param_column = {"filtering": "Selektywność", "correlation": "Warunki"}.get(scenario)
    o = 1 if param_column else 0
    header = [
        (f"{param_column} & " if param_column else "")
        + "Reguły & \\multicolumn{2}{c}{Silnik autorski [µs]} & \\multicolumn{3}{c}{Drools [µs]} & Drools / \\\\",
        f"\\cmidrule(lr){{{2 + o}-{3 + o}}}\\cmidrule(lr){{{4 + o}-{6 + o}}}",
        ("& " if param_column else "") + "& średnia & p99 & średnia & mediana & p99 & autorski \\\\",
    ]
    body = []
    for param in params:
        if body:
            body.append("\\midrule")
        for i, n in enumerate(rule_counts(times, scenario, param)):
            c = times[(scenario, "custom", n, param)]
            d = times[(scenario, "drools-exec", n, param)]
            first = ""
            if param_column:
                first = (tex(VARIANTS[(scenario, param)].split()[0]) if i == 0 else "") + " & "
            body.append(first + f"{pl(n, 0)} & {fmt_time(mean(c['mean']))} & {fmt_time(mean(c['p99']))} & "
                        f"{fmt_time(mean(d['mean']))} & {fmt_time(mean(d['p50']))} & {fmt_time(mean(d['p99']))} & "
                        f"{fmt_ratio(mean(d['mean']) / mean(c['mean']))} \\\\")
    write_table(path, caption, label, "l" * o + "r" * 7, header, body)


def grouped_rows(keys):
    previous = None
    for scenario, param in keys:
        name = SCENARIO_NAMES[scenario].capitalize() if scenario != previous else ""
        yield name, tex(VARIANTS[(scenario, param)]) or "--"
        previous = scenario


def memory_table(memory, path):
    counts = sorted({key[2] for key in memory})
    body = []
    for (scenario, param), (name, variant) in zip(VARIANTS, grouped_rows(VARIANTS)):
        cells = []
        for n in counts:
            c, d = memory.get((scenario, "custom", n, param)), memory.get((scenario, "drools-exec", n, param))
            cells.append(f"{pl(mean(c), 0)} / {pl(mean(d), 0)}" if c and d else "--")
        body.append(f"{name} & {variant} & " + " & ".join(cells) + " \\\\")
    header = ["Scenariusz & Wariant & " + " & ".join(f"{pl(n, 0)} reguł" for n in counts) + " \\\\"]
    write_table(path, "Pamięć zajęta przez silnik po wypełnieniu okien, autorski / Drools [MiB]",
                "tab:pamiec", "ll" + "r" * len(counts), header, body)


def stats_table(stats, path):
    order = list(SCENARIO_NAMES)
    keys = sorted(stats, key=lambda k: (order.index(k[0]), k[2], k[1]))
    body, previous = [], None
    for (scenario, n, param), (name, variant) in zip(keys, grouped_rows((k[0], k[2]) for k in keys)):
        if previous and previous[0] != scenario:
            body.append("\\midrule")
        if previous == (scenario, param):
            variant = ""
        per_event, share = stats[(scenario, n, param)]
        body.append(f"{name} & {variant} & {pl(n, 0)} & {pl(per_event, 2)} & {pl(share, 2)} \\\\")
        previous = (scenario, param)
    header = ["Scenariusz & Wariant & Reguły & Wyzwalane na zdarzenie & Udział [\\%] \\\\"]
    write_table(path, "Średnia liczba reguł wyzwalanych przez jedno zdarzenie", "tab:wyzwalane",
                "llrrr", header, body)


def allocation_table(times, path, rules=5000):
    body = []
    for scenario, param in VARIANTS:
        c = mean(times[(scenario, "custom", rules, param)]["bytes"])
        d = mean(times[(scenario, "drools-exec", rules, param)]["bytes"])
        name = tex(variant_label(scenario, param))
        body.append(f"{name[0].upper() + name[1:]} & {pl(c, 0)} & {pl(d, 0)} & "
                    f"{fmt_ratio(d / c) if c else '--'} \\\\")
    write_table(path, f"Pamięć alokowana na jedno zdarzenie przy {pl(rules, 0)} regułach [B]", "tab:alokacje",
                "lrrr", ["Scenariusz & Silnik autorski & Drools & Drools / autorski \\\\"], body)


def repeatability_table(times, run_count, path):
    body = []
    for scenario, name in SCENARIO_NAMES.items():
        spreads = [max((max(v["mean"]) - min(v["mean"])) / mean(v["mean"]) * 100
                       for k, v in times.items() if k[0] == scenario and k[1] == engine)
                   for engine in ENGINES]
        body.append(f"{name.capitalize()} & {pl(spreads[0], 1)} & {pl(spreads[1], 1)} \\\\")
    write_table(path, f"Największa różnica średniego czasu między {run_count} przebiegami pomiarów [\\%]",
                "tab:powtarzalnosc", "lrr", ["Scenariusz & Silnik autorski & Drools \\\\"], body)


# ---------- main ----------

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("runs", nargs="+", type=Path)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    out = args.out
    out.mkdir(parents=True, exist_ok=True)

    times, memory, stats = read_runs(args.runs)
    params = {scenario: [p for s, p in VARIANTS if s == scenario] for scenario in SCENARIO_NAMES}

    time_figure(times, "filtering", params["filtering"], out / "rys_filtrowanie.pdf")
    time_figure(times, "correlation", params["correlation"], out / "rys_korelacja.pdf")
    time_figure(times, "aggregation", params["aggregation"], out / "rys_agregacja.pdf")
    ratio_figure(times, out / "rys_porownanie.pdf")
    memory_figure(memory, out / "rys_pamiec.pdf")

    caption = "Czas przetwarzania jednego zdarzenia w scenariuszu "
    time_table(times, "filtering", params["filtering"], caption + "filtrowania", "tab:filtrowanie",
               out / "tab_filtrowanie.tex")
    time_table(times, "correlation", params["correlation"], caption + "korelacji w czasie", "tab:korelacja",
               out / "tab_korelacja.tex")
    time_table(times, "aggregation", params["aggregation"], caption + "agregacji", "tab:agregacja",
               out / "tab_agregacja.tex")
    memory_table(memory, out / "tab_pamiec.tex")
    stats_table(stats, out / "tab_wyzwalane.tex")
    allocation_table(times, out / "tab_alokacje.tex")
    repeatability_table(times, len(args.runs), out / "tab_powtarzalnosc.tex")
    print(f"Written to {out.resolve()}")


if __name__ == "__main__":
    main()
