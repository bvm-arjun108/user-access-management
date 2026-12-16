#!/usr/bin/env python3
"""
excel_to_json.py - Convert any Excel file (.xlsx, .xlsm, .xls, .ods) or CSV to JSON.

Output shape (default):
    {
      "Sheet1": [ {"col_a": 1, "col_b": "x"}, ... ],
      "Sheet2": [ ... ]
    }

Usage:
    python excel_to_json.py data.xlsx                    # all tabs -> data.json next to the input
    python excel_to_json.py data.xlsx -o out.json        # choose the output file
    python excel_to_json.py data.xlsx --stdout           # print instead of saving
    python excel_to_json.py data.xlsx --sheet Sales      # a single sheet -> list of rows
    python excel_to_json.py data.xlsx --no-header        # rows as arrays, no header row
    python excel_to_json.py data.xlsx --header-row 3     # header is on row 3 (1-based)
    python excel_to_json.py data.xlsx --keep-empty       # keep fully empty rows/cols

Requirements:
    pip install pandas openpyxl        # .xlsx / .xlsm
    pip install xlrd                   # legacy .xls (optional)
    pip install odfpy                  # .ods (optional)
"""

import argparse
import datetime as dt
import decimal
import json
import math
import sys
from pathlib import Path

import pandas as pd


def to_json_safe(value):
    """Turn pandas/numpy/Excel cell values into JSON-serializable Python values."""
    if value is None:
        return None
    # NaN / NaT / pd.NA -> null
    try:
        if pd.isna(value):
            return None
    except (TypeError, ValueError):
        pass  # arrays/lists fall through

    if isinstance(value, dt.datetime):  # includes pd.Timestamp
        # Midnight-only timestamps are usually plain dates in Excel
        if value.time() == dt.time(0, 0) and value.tzinfo is None:
            return value.date().isoformat()
        return value.isoformat()
    if isinstance(value, (dt.date, dt.time)):
        return value.isoformat()
    if isinstance(value, pd.Timedelta):
        return str(value)
    if isinstance(value, decimal.Decimal):
        return float(value)

    # numpy scalars -> native Python
    if hasattr(value, "item") and not isinstance(value, (str, bytes)):
        try:
            value = value.item()
        except (ValueError, AttributeError):
            pass

    if isinstance(value, float):
        if math.isinf(value):
            return None
        # 5.0 -> 5 so IDs/counts don't turn into floats
        if value.is_integer():
            return int(value)
    if isinstance(value, bytes):
        return value.decode("utf-8", errors="replace")
    return value


def make_unique_headers(headers):
    """Clean header names and de-duplicate them (Name, Name -> Name, Name_2)."""
    seen = {}
    result = []
    for i, h in enumerate(headers):
        name = "" if h is None or (isinstance(h, float) and math.isnan(h)) else str(h).strip()
        if not name or name.lower().startswith("unnamed:"):
            name = f"column_{i + 1}"
        if name in seen:
            seen[name] += 1
            name = f"{name}_{seen[name]}"
        else:
            seen[name] = 1
        result.append(name)
    return result


def read_sheets(path: Path, sheet=None, header_row=1, no_header=False):
    """Return {sheet_name: DataFrame} for the file. Header is always handled manually."""
    suffix = path.suffix.lower()
    if suffix in (".csv", ".tsv", ".txt"):
        sep = "\t" if suffix == ".tsv" else None
        df = pd.read_csv(path, header=None, sep=sep, engine="python", dtype=object)
        return {path.stem: df}

    engine = None
    if suffix == ".xls":
        engine = "xlrd"
    elif suffix == ".ods":
        engine = "odf"
    elif suffix == ".xlsb":
        engine = "pyxlsb"

    sheet_name = sheet if sheet is not None else None  # None = all sheets
    if isinstance(sheet_name, str) and sheet_name.isdigit():
        sheet_name = int(sheet_name)  # allow --sheet 0 for the first sheet

    data = pd.read_excel(path, sheet_name=sheet_name, header=None, engine=engine)
    if isinstance(data, pd.DataFrame):  # single sheet requested
        name = sheet_name if isinstance(sheet_name, str) else pd.ExcelFile(path, engine=engine).sheet_names[sheet_name]
        return {name: data}
    return data


def sheet_to_records(df: pd.DataFrame, header_row=1, no_header=False, keep_empty=False):
    if not keep_empty:
        df = df.dropna(how="all").dropna(axis=1, how="all")
        # dropna keeps original index; reset so header_row counts from the first non-empty row
        df = df.reset_index(drop=True)

    if df.empty:
        return []

    if no_header:
        return [[to_json_safe(v) for v in row] for row in df.itertuples(index=False, name=None)]

    h = max(header_row - 1, 0)
    if h >= len(df):
        return []
    headers = make_unique_headers(df.iloc[h].tolist())
    body = df.iloc[h + 1 :]

    records = []
    for row in body.itertuples(index=False, name=None):
        records.append({k: to_json_safe(v) for k, v in zip(headers, row)})
    return records


def excel_to_json(path, sheet=None, header_row=1, no_header=False, keep_empty=False):
    path = Path(path)
    if not path.exists():
        raise FileNotFoundError(path)
    sheets = read_sheets(path, sheet=sheet, header_row=header_row, no_header=no_header)
    result = {
        str(name): sheet_to_records(df, header_row, no_header, keep_empty)
        for name, df in sheets.items()
    }
    # A single requested sheet returns just its rows
    if sheet is not None and len(result) == 1:
        return next(iter(result.values()))
    return result


def main():
    p = argparse.ArgumentParser(description="Convert an Excel/CSV file to JSON.")
    p.add_argument("input", help="Path to .xlsx, .xlsm, .xls, .ods, .xlsb or .csv file")
    p.add_argument("-o", "--output",
                   help="Output JSON file (default: same name as the input, .json, same folder)")
    p.add_argument("--stdout", action="store_true", help="Print JSON instead of saving a file")
    p.add_argument("-s", "--sheet", help="Only convert this sheet (name, or 0-based index)")
    p.add_argument("--header-row", type=int, default=1,
                   help="1-based row number that holds the column headers (default: 1)")
    p.add_argument("--no-header", action="store_true",
                   help="Treat every row as data; output rows as arrays")
    p.add_argument("--keep-empty", action="store_true",
                   help="Keep fully empty rows and columns")
    p.add_argument("--indent", type=int, default=2, help="JSON indent (0 for compact)")
    args = p.parse_args()

    try:
        data = excel_to_json(args.input, args.sheet, args.header_row, args.no_header, args.keep_empty)
    except FileNotFoundError:
        sys.exit(f"Error: file not found: {args.input}")
    except ImportError as e:
        sys.exit(f"Error: missing dependency - {e}")
    except ValueError as e:
        sys.exit(f"Error: {e}")

    text = json.dumps(data, indent=args.indent or None, ensure_ascii=False, default=str)
    if args.stdout:
        print(text)
        return
    out = Path(args.output) if args.output else Path(args.input).with_suffix(".json")
    out.write_text(text, encoding="utf-8")
    if isinstance(data, dict):
        summary = ", ".join(f"{name} ({len(rows)} rows)" for name, rows in data.items())
    else:
        summary = f"{len(data)} rows"
    print(f"Wrote {out}  ->  {summary}", file=sys.stderr)


if __name__ == "__main__":
    main()
