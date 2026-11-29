#!/usr/bin/env python3
import sys

import _hook_common as hc


def main() -> None:
    if len(sys.argv) < 2:
        sys.exit("usage: log-design-decision.py <결정 내용> [맥락]")
    hc.log_decision("design", "decide", sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else "")


if __name__ == "__main__":
    main()
