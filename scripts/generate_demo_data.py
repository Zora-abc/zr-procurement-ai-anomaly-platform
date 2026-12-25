# -*- coding: utf-8 -*-
"""
采购商品数据智能分析与异常跟进平台 - 样例数据生成脚本
生成一份包含成功/失败操作的 CSV 导入文件（纯标准库，无需 pandas），
用于测试 EasyExcel/CSV 导入与异常自动分类。
用法: python scripts/generate_demo_data.py
"""
import csv
import os
import random
from datetime import datetime, timedelta

random.seed(20261225)

CATEGORIES = {
    "食品饮料": ["伊利", "蒙牛", "农夫山泉", "可口可乐", "三只松鼠"],
    "日用百货": ["维达", "蓝月亮", "清风", "舒肤佳"],
    "办公用品": ["晨光", "得力", "齐心", "双飞燕"],
    "数码家电": ["联想", "公牛", "飞利浦", "罗技"],
    "服饰鞋帽": ["海澜之家", "李宁", "南极人"],
}
PREFIX = {"食品饮料": "FD", "日用百货": "RY", "办公用品": "BG", "数码家电": "DG", "服饰鞋帽": "FS"}
FAIL_REASONS = ["编码已存在", "库存不足", "权限不足", "字段格式错误", "分类不存在", "并发冲突", "数据被引用无法删除"]
OP_TYPES = ["CREATE", "UPDATE", "DELETE"]
HEADERS = ["批次号", "操作流水号", "商品编码", "商品名称", "分类", "品牌", "规格", "单位",
           "采购价", "销售价", "库存", "操作类型", "操作结果", "失败原因", "操作人", "操作时间"]

batch_no = "BATCH-DEMO-" + datetime.now().strftime("%Y%m%d")
base = datetime.now() - timedelta(days=20)
rows = []
for i in range(1, 121):
    category = random.choice(list(CATEGORIES.keys()))
    brand = random.choice(CATEGORIES[category])
    sku = f"SKU-{PREFIX[category]}-{random.randint(1, 8):04d}"
    op_type = random.choices(OP_TYPES, weights=[5, 4, 1])[0]
    failed = random.random() < 0.18
    op_time = base + timedelta(days=random.randint(0, 19), hours=random.randint(0, 23))
    rows.append([
        batch_no, f"OP-{i:05d}", sku, f"{brand}{category}精选商品{i}", category, brand,
        "标准装", "件", f"{random.uniform(10, 300):.2f}", f"{random.uniform(15, 450):.2f}",
        str(random.choice([0, random.randint(10, 300)])), op_type,
        "FAILED" if failed else "SUCCESS", random.choice(FAIL_REASONS) if failed else "",
        "操作员", op_time.strftime("%Y-%m-%d %H:%M:%S")
    ])

out_dir = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "docs")
os.makedirs(out_dir, exist_ok=True)
out_path = os.path.join(out_dir, "采购商品操作明细_样例.csv")
with open(out_path, "w", newline="", encoding="utf-8-sig") as f:
    w = csv.writer(f)
    w.writerow(HEADERS)
    w.writerows(rows)
print(f"[zr] 已生成样例数据: {out_path} ({len(rows)} 行, 失败 {sum(1 for r in rows if r[12] == 'FAILED')} 行)")
