//! The walk's test documents have to be real PDFs the engine can read, or a tool looks broken
//! when the fixture is at fault. This checks the hand-built one used for forms and bookmarks.

use std::path::PathBuf;

use pdf_core::forms_bookmarks::{fill_form_fields, list_bookmarks, list_form_fields};

fn fixture() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../../fixtures/form_outline.pdf")
}

#[test]
fn fixture_lists_one_field_and_one_bookmark() {
    let path = fixture();
    assert!(path.exists(), "missing fixture at {}", path.display());
    let fields = list_form_fields(&path).expect("fixture must parse");
    assert_eq!(fields.len(), 1, "fields: {fields:?}");
    assert_eq!(fields[0].name, "full_name");
    assert_eq!(fields[0].field_type, "text");
    let marks = list_bookmarks(&path).expect("fixture must parse");
    assert_eq!(marks.len(), 1, "bookmarks: {marks:?}");
    assert_eq!(marks[0].title, "Chapter One");
}

#[test]
fn filling_the_fixture_field_sticks() {
    let dir = std::env::temp_dir().join("qirtas-fixture-fill");
    std::fs::create_dir_all(&dir).unwrap();
    let out = dir.join("filled.pdf");
    let mut values = std::collections::HashMap::new();
    values.insert("full_name".to_string(), "ANIR".to_string());
    let filled = fill_form_fields(&fixture(), &values, &out).expect("fill must work");
    assert_eq!(filled, 1);
    let after = list_form_fields(&out).expect("filled file must parse");
    assert_eq!(after[0].value, "ANIR");
}
