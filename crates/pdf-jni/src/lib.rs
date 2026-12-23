//! JNI bridge between the Android app and the offline PDF engine.
//!
//! Every operation is reached through one entry point, `call(op, argsJson)`, which returns a
//! JSON envelope: `{"ok":true,"data":...}` or `{"ok":false,"error":"..."}`. Arguments are the
//! same shapes the desktop surface uses, so the engine code stays untouched.

use std::collections::HashMap;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::PathBuf;

use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use serde::Serialize;
use serde_json::{json, Value};

use pdf_core::{
    add_freehand_ink, add_header_footer_bates, add_highlight_rect, add_redact_rect, add_stamp,
    add_sticky_note, add_text_annotation, add_watermark, burst_pdf, compare_pdfs, compress_pdf,
    create_sample_pdf, create_template_pdf, crop_pages, delete_pdf_image, docx_to_pdf,
    edit_text_block_in_place, export_pages_to_images, export_to_docx, export_to_html,
    export_to_markdown, extract_text, fill_form_fields, find_and_replace_text, images_to_pdf,
    insert_blank_page, insert_image_on_page, inspect_page_elements, inspect_pdf, list_bookmarks,
    list_form_fields, merge_pdfs, parse_page_ranges, preflight_audit, protect_pdf, render_page_png,
    replace_pdf_image, reorder_and_transform, rotate_pages, sanitize_metadata, search_text,
    split_pdf, stamp_signature_png, summarize_pdf, unlock_pdf, update_metadata, CompressOptions,
    CompressPreset, CropMargins, HeaderFooterConfig, ImageExportFormat, NormPoint, NormalizedRect,
    PageTransform, RgbColor, TemplateKind,
};

// ---------------------------------------------------------------- argument helpers

fn a_str(a: &Value, k: &str) -> Result<String, String> {
    a.get(k)
        .and_then(|v| v.as_str())
        .map(|s| s.to_string())
        .ok_or_else(|| format!("missing argument '{k}'"))
}

fn a_path(a: &Value, k: &str) -> Result<PathBuf, String> {
    Ok(PathBuf::from(a_str(a, k)?))
}

fn a_u32(a: &Value, k: &str) -> Result<u32, String> {
    a.get(k)
        .and_then(|v| v.as_u64())
        .map(|v| v as u32)
        .ok_or_else(|| format!("missing argument '{k}'"))
}

fn a_f32(a: &Value, k: &str) -> Result<f32, String> {
    a.get(k)
        .and_then(|v| v.as_f64())
        .map(|v| v as f32)
        .ok_or_else(|| format!("missing argument '{k}'"))
}

fn o_str(a: &Value, k: &str) -> Option<String> {
    a.get(k).and_then(|v| v.as_str()).map(|s| s.to_string())
}

fn o_f32(a: &Value, k: &str) -> Option<f32> {
    a.get(k).and_then(|v| v.as_f64()).map(|v| v as f32)
}

fn o_u32(a: &Value, k: &str) -> Option<u32> {
    a.get(k).and_then(|v| v.as_u64()).map(|v| v as u32)
}

fn b_of(a: &Value, k: &str) -> bool {
    a.get(k).and_then(|v| v.as_bool()).unwrap_or(false)
}

fn str_list(a: &Value, k: &str) -> Vec<String> {
    a.get(k)
        .and_then(|v| v.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|v| v.as_str().map(|s| s.to_string()))
                .collect()
        })
        .unwrap_or_default()
}

fn json_of<T: Serialize>(v: T) -> Result<Value, String> {
    serde_json::to_value(v).map_err(|e| e.to_string())
}

fn sub<T: serde::de::DeserializeOwned>(a: &Value, k: &str) -> Result<T, String> {
    let v = a
        .get(k)
        .cloned()
        .ok_or_else(|| format!("missing argument '{k}'"))?;
    serde_json::from_value(v).map_err(|e| format!("invalid '{k}': {e}"))
}

/// Page spec such as "1-3, 5" resolved against the document, or `None` for every page.
fn pages_of(a: &Value, key: &str, path: &PathBuf) -> Result<Option<Vec<u32>>, String> {
    match o_str(a, key) {
        Some(spec) if !spec.trim().is_empty() => {
            let meta = inspect_pdf(path).map_err(|e| e.to_string())?;
            let pages = parse_page_ranges(&spec, meta.page_count).map_err(|e| e.to_string())?;
            Ok(Some(pages))
        }
        _ => Ok(None),
    }
}

fn write_bytes(path: &PathBuf, bytes: &[u8]) -> Result<(), String> {
    std::fs::write(path, bytes).map_err(|e| e.to_string())
}

// ---------------------------------------------------------------- dispatch

fn dispatch(op: &str, a: &Value) -> Result<Value, String> {
    match op {
        "inspect" => {
            let p = a_path(a, "path")?;
            json_of(inspect_pdf(&p).map_err(|e| e.to_string())?)
        }
        "text" => {
            let p = a_path(a, "path")?;
            let pages = pages_of(a, "pages", &p)?;
            let text = extract_text(&p, pages.as_deref()).map_err(|e| e.to_string())?;
            Ok(json!({ "text": text }))
        }
        "search" => {
            let p = a_path(a, "path")?;
            let q = a_str(a, "query")?;
            json_of(search_text(&p, &q).map_err(|e| e.to_string())?)
        }
        "render" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let scale = o_f32(a, "scale").unwrap_or(1.5);
            let out = a_path(a, "out")?;
            let rendered = render_page_png(&p, page, scale).map_err(|e| e.to_string())?;
            write_bytes(&out, &rendered.png_bytes)?;
            Ok(json!({
                "page_number": rendered.page_number,
                "width": rendered.width,
                "height": rendered.height,
                "path": out.to_string_lossy(),
            }))
        }
        "merge" => {
            let inputs: Vec<PathBuf> = str_list(a, "inputs").into_iter().map(PathBuf::from).collect();
            let out = a_path(a, "output")?;
            let pages = merge_pdfs(&inputs, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": pages }))
        }
        "split" => {
            let p = a_path(a, "path")?;
            let spec = a_str(a, "pages")?;
            let out = a_path(a, "output")?;
            let pages = split_pdf(&p, &spec, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": pages }))
        }
        "organize" => {
            let p = a_path(a, "path")?;
            let transforms: Vec<PageTransform> = sub(a, "transforms")?;
            let out = a_path(a, "output")?;
            let pages = reorder_and_transform(&p, &transforms, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": pages }))
        }
        "rotate" => {
            let p = a_path(a, "path")?;
            let degrees = o_u32(a, "degrees").unwrap_or(90) as i32;
            let pages = pages_of(a, "pages", &p)?;
            let out = a_path(a, "output")?;
            let n = rotate_pages(&p, pages.as_deref(), degrees, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n }))
        }
        "burst" => {
            let p = a_path(a, "path")?;
            let per = a_u32(a, "pages_per_chunk")?;
            let dir = a_path(a, "output_dir")?;
            let files = burst_pdf(&p, per, &dir).map_err(|e| e.to_string())?;
            let list: Vec<String> = files
                .iter()
                .map(|f| f.to_string_lossy().to_string())
                .collect();
            Ok(json!({ "files": list }))
        }
        "compress" => {
            let p = a_path(a, "path")?;
            let preset: CompressPreset = sub(a, "preset").unwrap_or(CompressPreset::Balanced);
            let out = a_path(a, "output")?;
            let report = compress_pdf(&p, CompressOptions::from_preset(preset), &out)
                .map_err(|e| e.to_string())?;
            json_of(report)
        }
        "crop" => {
            let p = a_path(a, "path")?;
            let margins: CropMargins = sub(a, "margins")?;
            let pages = pages_of(a, "pages", &p)?;
            let out = a_path(a, "output")?;
            let n = crop_pages(&p, margins, pages.as_deref(), &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n }))
        }
        "bates" => {
            let p = a_path(a, "path")?;
            let cfg: HeaderFooterConfig = sub(a, "config")?;
            let out = a_path(a, "output")?;
            let n = add_header_footer_bates(&p, &cfg, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n }))
        }
        "watermark" => {
            let p = a_path(a, "path")?;
            let text = a_str(a, "text")?;
            let opacity = o_f32(a, "opacity").unwrap_or(0.16);
            let font_size = o_f32(a, "font_size").unwrap_or(64.0);
            let out = a_path(a, "output")?;
            let n = add_watermark(&p, &text, opacity, font_size, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n }))
        }
        "sign" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let rect: NormalizedRect = sub(a, "rect")?;
            let png_path = a_path(a, "signature")?;
            let bytes = std::fs::read(&png_path).map_err(|e| e.to_string())?;
            let out = a_path(a, "output")?;
            stamp_signature_png(&p, page, &bytes, rect, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "insert_blank" => {
            let p = a_path(a, "path")?;
            let after = a_u32(a, "after_page")?;
            let out = a_path(a, "output")?;
            let n = insert_blank_page(&p, after, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n }))
        }
        "insert_image" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let image = a_path(a, "image")?;
            let rect: NormalizedRect = sub(a, "rect")?;
            let out = a_path(a, "output")?;
            insert_image_on_page(&p, page, &image, rect, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "protect" => {
            let p = a_path(a, "path")?;
            let password = a_str(a, "password")?;
            let out = a_path(a, "output")?;
            protect_pdf(&p, &password, None, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "unlock" => {
            let p = a_path(a, "path")?;
            let password = a_str(a, "password")?;
            let out = a_path(a, "output")?;
            unlock_pdf(&p, &password, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "sanitize" => {
            let p = a_path(a, "path")?;
            let out = a_path(a, "output")?;
            let n = sanitize_metadata(&p, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "removed": n }))
        }
        "compare" => {
            let a_path_in = a_path(a, "path_a")?;
            let b_path_in = a_path(a, "path_b")?;
            let page = o_u32(a, "page").unwrap_or(1);
            let out = a_path(a, "diff_out")?;
            let report =
                compare_pdfs(&a_path_in, &b_path_in, page).map_err(|e| e.to_string())?;
            write_bytes(&out, &report.diff_png_bytes)?;
            Ok(json!({
                "page_number": report.page_number,
                "pages_a": report.pages_a,
                "pages_b": report.pages_b,
                "diff_pixel_percent": report.diff_pixel_percent,
                "added_lines": report.added_lines,
                "removed_lines": report.removed_lines,
                "path": out.to_string_lossy(),
            }))
        }
        "summary" => {
            let p = a_path(a, "path")?;
            let max_points = o_u32(a, "max_points").unwrap_or(6) as usize;
            json_of(summarize_pdf(&p, max_points).map_err(|e| e.to_string())?)
        }
        "preflight" => {
            let p = a_path(a, "path")?;
            json_of(preflight_audit(&p).map_err(|e| e.to_string())?)
        }
        "bookmarks" => {
            let p = a_path(a, "path")?;
            json_of(list_bookmarks(&p).map_err(|e| e.to_string())?)
        }
        "forms" => {
            let p = a_path(a, "path")?;
            json_of(list_form_fields(&p).map_err(|e| e.to_string())?)
        }
        "fill_forms" => {
            let p = a_path(a, "path")?;
            let values: HashMap<String, String> = sub(a, "values")?;
            let out = a_path(a, "output")?;
            let n = fill_form_fields(&p, &values, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "filled": n }))
        }
        "export_docx" => {
            let p = a_path(a, "path")?;
            let out = a_path(a, "output")?;
            let n = export_to_docx(&p, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n, "path": out.to_string_lossy() }))
        }
        "export_md" => {
            let p = a_path(a, "path")?;
            let out = a_path(a, "output")?;
            let n = export_to_markdown(&p, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n, "path": out.to_string_lossy() }))
        }
        "export_html" => {
            let p = a_path(a, "path")?;
            let out = a_path(a, "output")?;
            let n = export_to_html(&p, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n, "path": out.to_string_lossy() }))
        }
        "export_images" => {
            let p = a_path(a, "path")?;
            let dir = a_path(a, "output_dir")?;
            let fmt: ImageExportFormat = sub(a, "format").unwrap_or(ImageExportFormat::Png);
            let dpi = o_f32(a, "dpi").unwrap_or(150.0);
            let pages = pages_of(a, "pages", &p)?;
            let written = export_pages_to_images(&p, &dir, fmt, dpi, pages.as_deref())
                .map_err(|e| e.to_string())?;
            let list: Vec<String> = written
                .iter()
                .map(|f| f.to_string_lossy().to_string())
                .collect();
            Ok(json!({ "files": list }))
        }
        "images_to_pdf" => {
            let inputs: Vec<PathBuf> = str_list(a, "inputs").into_iter().map(PathBuf::from).collect();
            let out = a_path(a, "output")?;
            let n = images_to_pdf(&inputs, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n }))
        }
        "template" => {
            let kind: TemplateKind = sub(a, "kind")?;
            let out = a_path(a, "output")?;
            create_template_pdf(kind, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "path": out.to_string_lossy() }))
        }
        "sample" => {
            let out = a_path(a, "output")?;
            let pages = o_u32(a, "pages").unwrap_or(4);
            create_sample_pdf(&out, pages).map_err(|e| e.to_string())?;
            Ok(json!({ "path": out.to_string_lossy() }))
        }
        "docx_to_pdf" => {
            let p = a_path(a, "path")?;
            let out = a_path(a, "output")?;
            let n = docx_to_pdf(&p, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "pages": n }))
        }
        "update_metadata" => {
            let p = a_path(a, "path")?;
            let out = a_path(a, "output")?;
            update_metadata(
                &p,
                o_str(a, "title").as_deref(),
                o_str(a, "author").as_deref(),
                o_str(a, "subject").as_deref(),
                o_str(a, "keywords").as_deref(),
                &out,
            )
            .map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "page_elements" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            json_of(inspect_page_elements(&p, page).map_err(|e| e.to_string())?)
        }
        "edit_text" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let op_index = a_u32(a, "op_index")? as usize;
            let new_text = a_str(a, "new_text")?;
            let color: Option<RgbColor> = match a.get("color") {
                Some(v) if !v.is_null() => serde_json::from_value(v.clone()).ok(),
                _ => None,
            };
            let out = a_path(a, "output")?;
            edit_text_block_in_place(
                &p,
                page,
                op_index,
                &new_text,
                o_f32(a, "font_size"),
                o_f32(a, "x"),
                o_f32(a, "y"),
                color,
                b_of(a, "bold"),
                &out,
            )
            .map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "find_replace" => {
            let p = a_path(a, "path")?;
            let find = a_str(a, "find")?;
            let replace = a_str(a, "replace")?;
            let page = o_u32(a, "page");
            let out = a_path(a, "output")?;
            let n = find_and_replace_text(&p, &find, &replace, page, &out)
                .map_err(|e| e.to_string())?;
            Ok(json!({ "replaced": n }))
        }
        "replace_image" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let name = a_str(a, "xobject_name")?;
            let image = a_path(a, "image")?;
            let out = a_path(a, "output")?;
            replace_pdf_image(&p, page, &name, &image, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "delete_image" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let op_index = a_u32(a, "op_index")? as usize;
            let out = a_path(a, "output")?;
            delete_pdf_image(&p, page, op_index, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "sticky_note" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let author = o_str(a, "author").unwrap_or_default();
            let comment = a_str(a, "comment")?;
            let out = a_path(a, "output")?;
            add_sticky_note(
                &p,
                page,
                &author,
                &comment,
                o_f32(a, "x").unwrap_or(0.5),
                o_f32(a, "y").unwrap_or(0.5),
                &out,
            )
            .map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "ink" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let strokes: Vec<Vec<NormPoint>> = sub(a, "strokes")?;
            let width = o_f32(a, "width").unwrap_or(2.0);
            let color: RgbColor = sub(a, "color")?;
            let out = a_path(a, "output")?;
            add_freehand_ink(&p, page, &strokes, width, color, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "highlight" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let rect: NormalizedRect = sub(a, "rect")?;
            let color: RgbColor = sub(a, "color")?;
            let out = a_path(a, "output")?;
            add_highlight_rect(&p, page, rect, color, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "redact" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let rect: NormalizedRect = sub(a, "rect")?;
            let out = a_path(a, "output")?;
            add_redact_rect(&p, page, rect, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "stamp" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let label = a_str(a, "label")?;
            let rect: NormalizedRect = sub(a, "rect")?;
            let color: RgbColor = sub(a, "color")?;
            let out = a_path(a, "output")?;
            add_stamp(&p, page, &label, rect, color, &out).map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "add_text" => {
            let p = a_path(a, "path")?;
            let page = a_u32(a, "page")?;
            let text = a_str(a, "text")?;
            let color: RgbColor = sub(a, "color")?;
            let out = a_path(a, "output")?;
            add_text_annotation(
                &p,
                page,
                &text,
                o_f32(a, "x").unwrap_or(0.1),
                o_f32(a, "y").unwrap_or(0.1),
                o_f32(a, "font_size").unwrap_or(12.0),
                color,
                &out,
            )
            .map_err(|e| e.to_string())?;
            Ok(json!({ "done": true }))
        }
        "selftest" => selftest(a),
        "version" => Ok(json!({
            "engine": env!("CARGO_PKG_VERSION"),
            "core": "pdf-core",
        })),
        other => Err(format!("unknown operation '{other}'")),
    }
}

// ---------------------------------------------------------------- self test

fn png_fixture(dir: &PathBuf, name: &str) -> Result<PathBuf, String> {
    let mut img = image::RgbaImage::new(240, 90);
    for (x, y, px) in img.enumerate_pixels_mut() {
        if y > 18 && y < 72 && x > 10 && x < 230 {
            *px = image::Rgba([24, 24, 30, 200]);
        } else {
            *px = image::Rgba([0, 0, 0, 0]);
        }
    }
    let path = dir.join(name);
    img.save(&path).map_err(|e| e.to_string())?;
    Ok(path)
}

fn step(report: &mut Vec<Value>, name: &str, res: Result<Value, String>) {
    match res {
        Ok(v) => report.push(json!({ "step": name, "ok": true, "detail": v })),
        Err(e) => report.push(json!({ "step": name, "ok": false, "error": e })),
    }
}

fn selftest(a: &Value) -> Result<Value, String> {
    let dir = a_path(a, "dir")?;
    std::fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    let mut report: Vec<Value> = Vec::new();

    let sample = dir.join("sample.pdf");
    step(
        &mut report,
        "sample",
        dispatch("sample", &json!({ "output": sample, "pages": 4 })),
    );

    let second = dir.join("second.pdf");
    step(
        &mut report,
        "sample_second",
        dispatch("sample", &json!({ "output": second, "pages": 2 })),
    );

    step(
        &mut report,
        "inspect",
        dispatch("inspect", &json!({ "path": sample })),
    );
    step(
        &mut report,
        "render",
        dispatch(
            "render",
            &json!({ "path": sample, "page": 1, "scale": 1.2, "out": dir.join("page1.png") }),
        ),
    );
    step(
        &mut report,
        "text",
        dispatch("text", &json!({ "path": sample, "pages": "1-2" })),
    );
    step(
        &mut report,
        "search",
        dispatch("search", &json!({ "path": sample, "query": "sample" })),
    );
    step(
        &mut report,
        "preflight",
        dispatch("preflight", &json!({ "path": sample })),
    );
    step(
        &mut report,
        "summary",
        dispatch("summary", &json!({ "path": sample, "max_points": 5 })),
    );
    step(
        &mut report,
        "bookmarks",
        dispatch("bookmarks", &json!({ "path": sample })),
    );
    step(
        &mut report,
        "forms",
        dispatch("forms", &json!({ "path": sample })),
    );

    let merged = dir.join("merged.pdf");
    step(
        &mut report,
        "merge",
        dispatch(
            "merge",
            &json!({ "inputs": [sample, second], "output": merged }),
        ),
    );

    let split = dir.join("split.pdf");
    step(
        &mut report,
        "split",
        dispatch("split", &json!({ "path": merged, "pages": "1-2", "output": split })),
    );

    let rotated = dir.join("rotated.pdf");
    step(
        &mut report,
        "rotate",
        dispatch(
            "rotate",
            &json!({ "path": merged, "degrees": 90, "output": rotated }),
        ),
    );

    let organized = dir.join("organized.pdf");
    step(
        &mut report,
        "organize",
        dispatch(
            "organize",
            &json!({
                "path": merged,
                "transforms": [
                    { "source_page": 2, "rotate_delta": 90 },
                    { "source_page": 1, "rotate_delta": 0 }
                ],
                "output": organized
            }),
        ),
    );

    let burst_dir = dir.join("burst");
    step(
        &mut report,
        "burst",
        dispatch(
            "burst",
            &json!({ "path": merged, "pages_per_chunk": 2, "output_dir": burst_dir }),
        ),
    );

    let compressed = dir.join("compressed.pdf");
    step(
        &mut report,
        "compress",
        dispatch(
            "compress",
            &json!({ "path": merged, "preset": "balanced", "output": compressed }),
        ),
    );

    let cropped = dir.join("cropped.pdf");
    step(
        &mut report,
        "crop",
        dispatch(
            "crop",
            &json!({
                "path": merged,
                "margins": { "top": 0.05, "bottom": 0.05, "left": 0.05, "right": 0.05 },
                "output": cropped
            }),
        ),
    );

    let numbered = dir.join("numbered.pdf");
    step(
        &mut report,
        "bates",
        dispatch(
            "bates",
            &json!({
                "path": merged,
                "config": {
                    "header_text": "Qirtas",
                    "footer_text": null,
                    "include_page_numbers": true,
                    "bates_prefix": "EXH-",
                    "bates_start": 1,
                    "font_size": 9.0
                },
                "output": numbered
            }),
        ),
    );

    let watermarked = dir.join("watermarked.pdf");
    step(
        &mut report,
        "watermark",
        dispatch(
            "watermark",
            &json!({ "path": merged, "text": "CONFIDENTIAL", "opacity": 0.15, "font_size": 60.0, "output": watermarked }),
        ),
    );

    let sig = png_fixture(&dir, "sig.png")?;
    let signed = dir.join("signed.pdf");
    step(
        &mut report,
        "sign",
        dispatch(
            "sign",
            &json!({
                "path": merged,
                "page": 1,
                "signature": sig,
                "rect": { "x": 0.55, "y": 0.75, "width": 0.3, "height": 0.1 },
                "output": signed
            }),
        ),
    );

    let with_blank = dir.join("blank.pdf");
    step(
        &mut report,
        "insert_blank",
        dispatch("insert_blank", &json!({ "path": merged, "after_page": 1, "output": with_blank })),
    );

    let with_image = dir.join("with_image.pdf");
    step(
        &mut report,
        "insert_image",
        dispatch(
            "insert_image",
            &json!({
                "path": merged,
                "page": 1,
                "image": sig,
                "rect": { "x": 0.1, "y": 0.1, "width": 0.4, "height": 0.15 },
                "output": with_image
            }),
        ),
    );

    step(
        &mut report,
        "add_text",
        dispatch(
            "add_text",
            &json!({
                "path": merged, "page": 1, "text": "Qirtas", "x": 0.1, "y": 0.2, "font_size": 14.0,
                "color": { "r": 0.1, "g": 0.1, "b": 0.1 }, "output": dir.join("text.pdf")
            }),
        ),
    );

    step(
        &mut report,
        "highlight",
        dispatch(
            "highlight",
            &json!({
                "path": merged, "page": 1,
                "rect": { "x": 0.1, "y": 0.1, "width": 0.4, "height": 0.05 },
                "color": { "r": 1.0, "g": 0.9, "b": 0.2 }, "output": dir.join("highlight.pdf")
            }),
        ),
    );

    step(
        &mut report,
        "redact",
        dispatch(
            "redact",
            &json!({
                "path": merged, "page": 1,
                "rect": { "x": 0.1, "y": 0.3, "width": 0.3, "height": 0.04 },
                "output": dir.join("redacted.pdf")
            }),
        ),
    );

    step(
        &mut report,
        "stamp",
        dispatch(
            "stamp",
            &json!({
                "path": merged, "page": 1, "label": "APPROVED",
                "rect": { "x": 0.6, "y": 0.1, "width": 0.3, "height": 0.08 },
                "color": { "r": 0.1, "g": 0.55, "b": 0.25 }, "output": dir.join("stamped.pdf")
            }),
        ),
    );

    step(
        &mut report,
        "sticky_note",
        dispatch(
            "sticky_note",
            &json!({
                "path": merged, "page": 1, "author": "Qirtas", "comment": "Check this line",
                "x": 0.5, "y": 0.5, "output": dir.join("note.pdf")
            }),
        ),
    );

    step(
        &mut report,
        "ink",
        dispatch(
            "ink",
            &json!({
                "path": merged, "page": 1,
                "strokes": [[{ "x": 0.1, "y": 0.6 }, { "x": 0.2, "y": 0.65 }, { "x": 0.3, "y": 0.6 }]],
                "width": 2.5, "color": { "r": 0.85, "g": 0.15, "b": 0.2 },
                "output": dir.join("ink.pdf")
            }),
        ),
    );

    let protected = dir.join("protected.pdf");
    step(
        &mut report,
        "protect",
        dispatch("protect", &json!({ "path": merged, "password": "qirtas-test", "output": protected })),
    );

    let unlocked = dir.join("unlocked.pdf");
    step(
        &mut report,
        "unlock",
        dispatch("unlock", &json!({ "path": protected, "password": "qirtas-test", "output": unlocked })),
    );

    let sanitized = dir.join("sanitized.pdf");
    step(
        &mut report,
        "sanitize",
        dispatch("sanitize", &json!({ "path": merged, "output": sanitized })),
    );

    step(
        &mut report,
        "compare",
        dispatch(
            "compare",
            &json!({ "path_a": merged, "path_b": watermarked, "page": 1, "diff_out": dir.join("diff.png") }),
        ),
    );

    step(
        &mut report,
        "export_docx",
        dispatch("export_docx", &json!({ "path": merged, "output": dir.join("out.docx") })),
    );
    step(
        &mut report,
        "export_md",
        dispatch("export_md", &json!({ "path": merged, "output": dir.join("out.md") })),
    );
    step(
        &mut report,
        "export_html",
        dispatch("export_html", &json!({ "path": merged, "output": dir.join("out.html") })),
    );
    step(
        &mut report,
        "export_images",
        dispatch(
            "export_images",
            &json!({ "path": merged, "output_dir": dir.join("pages"), "format": "png", "dpi": 110.0 }),
        ),
    );
    step(
        &mut report,
        "images_to_pdf",
        dispatch(
            "images_to_pdf",
            &json!({ "inputs": [sig], "output": dir.join("from_images.pdf") }),
        ),
    );
    step(
        &mut report,
        "template",
        dispatch("template", &json!({ "kind": "invoice", "output": dir.join("invoice.pdf") })),
    );
    step(
        &mut report,
        "update_metadata",
        dispatch(
            "update_metadata",
            &json!({
                "path": merged, "title": "Qirtas", "author": "ANIR", "subject": "test", "keywords": "pdf",
                "output": dir.join("meta.pdf")
            }),
        ),
    );
    step(
        &mut report,
        "page_elements",
        dispatch("page_elements", &json!({ "path": merged, "page": 1 })),
    );
    step(
        &mut report,
        "find_replace",
        dispatch(
            "find_replace",
            &json!({ "path": merged, "find": "Sample", "replace": "Qirtas", "output": dir.join("replaced.pdf") }),
        ),
    );

    let passed = report
        .iter()
        .filter(|r| r.get("ok").and_then(|v| v.as_bool()).unwrap_or(false))
        .count();
    Ok(json!({
        "passed": passed,
        "total": report.len(),
        "steps": report,
    }))
}

// ---------------------------------------------------------------- JNI entry

fn envelope(op: &str, args: &Value) -> String {
    let outcome = catch_unwind(AssertUnwindSafe(|| dispatch(op, args)));
    match outcome {
        Ok(Ok(data)) => json!({ "ok": true, "data": data }).to_string(),
        Ok(Err(err)) => json!({ "ok": false, "error": err }).to_string(),
        Err(_) => json!({ "ok": false, "error": "internal engine error" }).to_string(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_anir_qirtas_engine_Engine_call(
    mut env: JNIEnv,
    _class: JClass,
    op: JString,
    args: JString,
) -> jstring {
    let op_str: String = match env.get_string(&op) {
        Ok(s) => s.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let args_str: String = match env.get_string(&args) {
        Ok(s) => s.into(),
        Err(_) => "{}".to_string(),
    };
    let args_value: Value = serde_json::from_str(&args_str).unwrap_or_else(|_| json!({}));
    let response = envelope(&op_str, &args_value);
    match env.new_string(response) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}
