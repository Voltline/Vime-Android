#!/usr/bin/env python3
"""Converts VimeML tiny_gpt_zh13 PyTorch weights (Chinese v2 / Japanese v6)
into the compact block-32 symmetric INT8 `.vimeml` (VML1) format for Android.

Can read directly from a local inference directory (`weights.pt` + `config.json`)
or download from HuggingFace if `--hf-repo` is provided.
"""
import argparse
import json
import struct
from pathlib import Path

import numpy as np
import torch

BLOCK_SIZE = 32


def quantize_q8_32(tensor: torch.Tensor) -> tuple[np.ndarray, np.ndarray]:
    arr = tensor.detach().cpu().float().contiguous().numpy()
    assert arr.ndim == 2 and arr.shape[1] % BLOCK_SIZE == 0, f"Unexpected shape {arr.shape}"
    rows, cols = arr.shape
    nb = cols // BLOCK_SIZE
    blocks = arr.reshape(rows, nb, BLOCK_SIZE)
    amax = np.max(np.abs(blocks), axis=-1)
    scales = (amax / 127.0).astype(np.float32)
    safe = np.where(scales > 0.0, scales, 1.0)[..., None]
    q = np.clip(np.rint(blocks / safe), -127, 127).astype(np.int8).reshape(rows, cols)
    return q, scales


def write_qmat(f, tensor: torch.Tensor):
    q, s = quantize_q8_32(tensor)
    f.write(q.tobytes())
    f.write(s.tobytes())


def convert(inference_dir: Path, out_path: Path):
    cfg = json.loads((inference_dir / "config.json").read_text("utf-8"))
    state = torch.load(inference_dir / "weights.pt", map_location="cpu", weights_only=True)
    if "model" in state and isinstance(state["model"], dict):
        state = state["model"]

    vocab = int(cfg["vocab_size"])
    ctx = int(cfg["context_length"])
    d_model = int(cfg["d_model"])
    n_heads = int(cfg["n_heads"])
    n_layers = int(cfg["n_layers"])
    d_ff = int(cfg["d_ff"])
    head_dim = d_model // n_heads
    norm_eps = float(cfg["norm_eps"])

    out_path.parent.mkdir(parents=True, exist_ok=True)
    with open(out_path, "wb") as f:
        header = struct.pack(
            "<4s9If5I",
            b"VML1",
            1,
            vocab,
            ctx,
            d_model,
            n_heads,
            n_layers,
            d_ff,
            head_dim,
            BLOCK_SIZE,
            norm_eps,
            0, 0, 0, 0, 0,
        )
        assert len(header) == 64
        f.write(header)

        pos_emb = state["position_embedding.weight"].detach().cpu().float().contiguous().numpy()
        assert pos_emb.shape == (ctx, d_model)
        f.write(pos_emb.tobytes())

        write_qmat(f, state["token_embedding.weight"])

        for l in range(n_layers):
            p = f"blocks.{l}."
            attn_norm = state[p + "attention_norm.weight"].detach().cpu().float().contiguous().numpy()
            assert attn_norm.shape == (d_model,)
            f.write(attn_norm.tobytes())
            write_qmat(f, state[p + "attention.qkv.weight"])
            write_qmat(f, state[p + "attention.projection.weight"])

            ffn_norm = state[p + "ffn_norm.weight"].detach().cpu().float().contiguous().numpy()
            assert ffn_norm.shape == (d_model,)
            f.write(ffn_norm.tobytes())
            write_qmat(f, state[p + "ffn.gate.weight"])
            write_qmat(f, state[p + "ffn.up.weight"])
            write_qmat(f, state[p + "ffn.down.weight"])

        final_norm = state["final_norm.weight"].detach().cpu().float().contiguous().numpy()
        assert final_norm.shape == (d_model,)
        f.write(final_norm.tobytes())

    size_mb = out_path.stat().st_size / (1024 * 1024)
    print(f"Converted {inference_dir} -> {out_path} ({size_mb:.2f} MiB)")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--input", type=Path, required=True, help="Inference dir containing config.json and weights.pt")
    ap.add_argument("--output", type=Path, required=True, help="Output .vimeml file path")
    args = ap.parse_args()
    convert(args.input, args.output)


if __name__ == "__main__":
    main()
