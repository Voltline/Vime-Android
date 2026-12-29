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


def _pick(state: dict, *keys: str) -> torch.Tensor:
    for k in keys:
        if k in state:
            return state[k]
    raise KeyError(f"None of keys found in state dict: {keys}")


def convert(inference_dir: Path, out_path: Path):
    cfg = json.loads((inference_dir / "config.json").read_text("utf-8"))
    state = torch.load(inference_dir / "weights.pt", map_location="cpu", weights_only=True)
    if "model" in state and isinstance(state["model"], dict):
        state = state["model"]

    vocab = int(cfg["vocab_size"])
    ctx = int(cfg["context_length"])
    d_model = int(cfg["d_model"])
    n_heads = int(cfg["n_heads"])
    n_kv_heads = int(cfg.get("n_kv_heads", n_heads))
    n_layers = int(cfg["n_layers"])
    d_ff = int(cfg["d_ff"])
    head_dim = d_model // n_heads
    norm_eps = float(cfg["norm_eps"])
    use_rope = cfg.get("pos_encoding") == "rope"
    use_qk_norm = bool(cfg.get("qk_norm", False))
    rope_theta = float(cfg.get("rope_theta", 10000.0))

    is_v2 = use_rope or use_qk_norm or (n_kv_heads != n_heads)
    if is_v2:
        if cfg.get("layer_kinds") and any(k != "attn" for k in cfg["layer_kinds"]):
            raise ValueError("VML2 only supports pure attention layers (no ShortConv)")
        if int(cfg.get("qkv_conv_kernel", 0)) != 0:
            raise ValueError("VML2 does not support qkv_conv_kernel != 0")
        if cfg.get("kv_sources") and any(s != -1 for s in cfg["kv_sources"]):
            raise ValueError("VML2 does not support cross-layer kv_sources")
        if cfg.get("layer_d_ffs"):
            raise ValueError("VML2 requires uniform d_ff")
        if int(cfg.get("d_emb", d_model)) != d_model:
            raise ValueError("VML2 requires d_emb == d_model")
        flags = (1 if use_rope else 0) | (2 if use_qk_norm else 0)
        rope_theta_u32 = struct.unpack("<I", struct.pack("<f", rope_theta))[0]
        magic, version = b"VML2", 2
        reserved = (n_kv_heads, flags, rope_theta_u32, 0, 0)
    else:
        magic, version = b"VML1", 1
        reserved = (0, 0, 0, 0, 0)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    with open(out_path, "wb") as f:
        header = struct.pack(
            "<4s9If5I",
            magic,
            version,
            vocab,
            ctx,
            d_model,
            n_heads,
            n_layers,
            d_ff,
            head_dim,
            BLOCK_SIZE,
            norm_eps,
            *reserved,
        )
        assert len(header) == 64
        f.write(header)

        if not use_rope:
            pos_emb = state["position_embedding.weight"].detach().cpu().float().contiguous().numpy()
            assert pos_emb.shape == (ctx, d_model)
            f.write(pos_emb.tobytes())

        write_qmat(f, state["token_embedding.weight"])

        for l in range(n_layers):
            p = f"blocks.{l}."
            attn_norm = _pick(state, p + "attn_norm.weight", p + "attention_norm.weight").detach().cpu().float().contiguous().numpy()
            assert attn_norm.shape == (d_model,)
            f.write(attn_norm.tobytes())

            if (p + "qkv.weight") in state:
                qkv_w = state[p + "qkv.weight"]
            elif (p + "attention.qkv.weight") in state:
                qkv_w = state[p + "attention.qkv.weight"]
            else:
                qkv_w = torch.cat([
                    _pick(state, p + "query.weight", p + "attention.query.weight"),
                    _pick(state, p + "key.weight", p + "attention.key.weight"),
                    _pick(state, p + "value.weight", p + "attention.value.weight"),
                ], dim=0)
            expected_qkv_rows = (n_heads + 2 * n_kv_heads) * head_dim
            assert tuple(qkv_w.shape) == (expected_qkv_rows, d_model), f"Unexpected qkv shape {qkv_w.shape}"
            write_qmat(f, qkv_w)

            if use_qk_norm:
                q_norm = _pick(state, p + "query_norm.weight").detach().cpu().float().contiguous().numpy()
                k_norm = _pick(state, p + "key_norm.weight").detach().cpu().float().contiguous().numpy()
                assert q_norm.shape == (head_dim,) and k_norm.shape == (head_dim,)
                f.write(q_norm.tobytes())
                f.write(k_norm.tobytes())

            proj_w = _pick(state, p + "projection.weight", p + "attention.projection.weight")
            write_qmat(f, proj_w)

            ffn_norm = state[p + "ffn_norm.weight"].detach().cpu().float().contiguous().numpy()
            assert ffn_norm.shape == (d_model,)
            f.write(ffn_norm.tobytes())

            if (p + "ffn.gate_up.weight") in state:
                gate_up = state[p + "ffn.gate_up.weight"]
                gate_w, up_w = gate_up[:d_ff], gate_up[d_ff:]
            else:
                gate_w = state[p + "ffn.gate.weight"]
                up_w = state[p + "ffn.up.weight"]
            write_qmat(f, gate_w)
            write_qmat(f, up_w)
            write_qmat(f, state[p + "ffn.down.weight"])

        final_norm = state["final_norm.weight"].detach().cpu().float().contiguous().numpy()
        assert final_norm.shape == (d_model,)
        f.write(final_norm.tobytes())

    size_mb = out_path.stat().st_size / (1024 * 1024)
    print(f"Converted {inference_dir} -> {out_path} ({magic.decode()}, {size_mb:.2f} MiB)")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--input", type=Path, required=True, help="Inference dir containing config.json and weights.pt")
    ap.add_argument("--output", type=Path, required=True, help="Output .vimeml file path")
    args = ap.parse_args()
    convert(args.input, args.output)


if __name__ == "__main__":
    main()
