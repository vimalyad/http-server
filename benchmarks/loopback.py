"""Measure local GETs against a running demo server. Only loopback is used."""
import argparse
import http.client
import math
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from statistics import median

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--clients", type=int, choices=range(1, 17), default=4)
    args = parser.parse_args()
    reference = (Path(__file__).resolve().parents[1] / "src/main/resources/index.html").read_bytes()

    def fetch(_):
        start = time.perf_counter()
        conn = http.client.HTTPConnection("127.0.0.1", args.port, timeout=5)
        try:
            conn.request("GET", "/", headers={"Connection": "close"})
            response = conn.getresponse()
            if response.status != 200 or response.read() != reference:
                raise RuntimeError("Expected HTTP 200 and the exact index.html bytes")
        finally:
            conn.close()
        return (time.perf_counter() - start) * 1000

    with ThreadPoolExecutor(max_workers=args.clients) as pool:
        list(pool.map(fetch, range(20)))
        start = time.perf_counter()
        elapsed = list(pool.map(fetch, range(200)))
        duration = time.perf_counter() - start
    p95 = sorted(elapsed)[math.ceil(0.95 * len(elapsed)) - 1]
    print(f"{len(elapsed)} verified responses, {args.clients} clients, "
          f"{len(elapsed) / duration:.1f} requests/s, median {median(elapsed):.2f} ms, p95 {p95:.2f} ms")

if __name__ == "__main__":
    main()
