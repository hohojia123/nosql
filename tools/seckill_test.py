# -*- coding: utf-8 -*-
"""
场景 2 演示脚本：同一库存下，对比「有 ZSET 分布式锁」和「无锁」的并发结果。

前置：
  1. Redis 容器、MySQL 容器已启动，db-nosql 已执行 schema.sql；
  2. 应用已在 http://127.0.0.1:8081 启动。

用法：
  python tools/seckill_test.py            # 默认库存 100，150 个并发请求
  python tools/seckill_test.py 200 100    # 200 个并发请求，库存 100

只使用标准库，避免依赖 requests。
"""

import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = "http://127.0.0.1:8081"
PHONE = "13800000000"
PASSWORD = "123456"
PRODUCT_ID = 1001


def call(method, path, token=None, body=None, params=None, timeout=30):
    url = BASE + path
    if params:
        url += "?" + urllib.parse.urlencode(params)

    data = None
    headers = {}
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token

    request = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        try:
            return json.loads(e.read().decode("utf-8"))
        except Exception:
            return {"code": e.code, "message": str(e)}
    except Exception as e:
        return {"code": -1, "message": str(e)}


def login():
    result = call("POST", "/auth/login", body={"phone": PHONE, "password": PASSWORD})
    if result.get("code") != 200:
        raise SystemExit("登录失败: " + json.dumps(result, ensure_ascii=False))
    return result["data"]["token"]


def set_lock(token, enabled):
    result = call("POST", "/admin/lock-switch", token=token,
                  params={"enabled": "true" if enabled else "false"})
    if result.get("code") != 200:
        raise SystemExit("切换锁开关失败: " + json.dumps(result, ensure_ascii=False))


def reset_stock(token, stock):
    result = call("POST", "/admin/reset-stock/%s" % PRODUCT_ID, token=token,
                  params={"stock": stock})
    if result.get("code") != 200:
        raise SystemExit("重置库存失败: " + json.dumps(result, ensure_ascii=False))


def buy(token, _index):
    started = time.time()
    result = call("POST", "/seckill/%s" % PRODUCT_ID, token=token, params={"qty": 1})
    cost_ms = (time.time() - started) * 1000
    return result.get("code"), result.get("message"), cost_ms


def final_stock(token):
    result = call("GET", "/products/%s" % PRODUCT_ID, token=token)
    if result.get("code") != 200:
        return None
    return result["data"]["stockQty"]


def run_case(token, name, lock_enabled, total, stock):
    set_lock(token, lock_enabled)
    reset_stock(token, stock)

    started = time.time()
    with ThreadPoolExecutor(max_workers=total) as pool:
        results = list(pool.map(lambda i: buy(token, i), range(total)))
    elapsed = time.time() - started

    success = sum(1 for code, _, _ in results if code == 200)
    failed = total - success
    reasons = {}
    for code, message, _ in results:
        if code != 200:
            reasons[message] = reasons.get(message, 0) + 1

    remaining = final_stock(token)
    sold = stock - remaining if remaining is not None else None
    oversell = max(0, success - stock)

    print("=" * 62)
    print(name)
    print("  初始库存: %d   并发请求: %d   成功: %d   失败: %d"
          % (stock, total, success, failed))
    print("  最终库存: %s   实际扣减: %s   账面超卖: %d" % (remaining, sold, oversell))
    print("  总耗时: %.2f 秒" % elapsed)
    print("  失败原因: %s" % (json.dumps(reasons, ensure_ascii=False) if reasons else "无"))
    return {
        "name": name,
        "stock": stock,
        "total": total,
        "success": success,
        "failed": failed,
        "remaining": remaining,
        "oversell": oversell,
        "elapsed": elapsed,
    }


def main():
    total = int(sys.argv[1]) if len(sys.argv) > 1 else 150
    stock = int(sys.argv[2]) if len(sys.argv) > 2 else 100

    token = login()
    print("登录成功，商品 ID = %s，开始并发对比..." % PRODUCT_ID)

    locked = run_case(token, "有锁：Redis ZSET 分布式锁", True, total, stock)
    unlocked = run_case(token, "无锁：先读后写（对照组）", False, total, stock)

    # 演示结束恢复为有锁，避免忘记切回去
    set_lock(token, True)

    print("=" * 62)
    print("对比结论")
    print("  有锁: 成功 %d，最终库存 %s，超卖 %d"
          % (locked["success"], locked["remaining"], locked["oversell"]))
    print("  无锁: 成功 %d，最终库存 %s，超卖 %d"
          % (unlocked["success"], unlocked["remaining"], unlocked["oversell"]))


if __name__ == "__main__":
    main()
