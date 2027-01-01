# ファイルインデックス（修正対象ファイルと定義されている関数・クラス）

- ファイル数: 89
- 関数数: 520
- クラス数: 35

## analyze_verif_failures.py

- 関数:
  - _has_nonzero_exit_code (L57)
  - _text_of (L69)
  - classify (L82)
  - load_records (L120)
  - _format_sample (L162)
  - print_summary (L173)
  - main (L222)

## apply_diff_test.py

- 関数:
  - read_text (L11)
  - write_text (L16)
  - sha256 (L21)
  - parse_unified_diff (L25)
  - apply_hunks (L67)
  - simulate_apply_diff (L103)
  - main (L126)

## ast_parser.py

- 関数:
  - parse_functions (L6)

## ast_practice.py

- クラス: AddTypeHints (L24)
- 関数:
  - AddTypeHints.visit_FunctionDef (L27)
  - main (L42)

## ast_range_study.py

- 関数:
  - iter_definitions (L58)
  - describe (L65)
  - find_by_name (L76)
  - extract_source_lines (L81)
  - main (L87)

## ast_segment_test.py

- 関数:
  - get_segment_lines (L14)
  - main (L23)
  - main.norm (L55)

## ast_transform_practice.py

- クラス: TypeHintTransformer (L48)
- 関数:
  - infer_arg_type (L43)
  - TypeHintTransformer.visit_FunctionDef (L51)
  - TypeHintTransformer._visit_args (L57)
  - TypeHintTransformer._visit_returns (L62)
  - TypeHintTransformer._all_args (L90)
  - transform_source (L102)
  - main (L111)

## ast_type_check_study.py

- クラス: FunctionTable (L114)
- 関数:
  - estimate_type (L24)
  - type_name_to_set (L69)
  - compatible (L99)
  - FunctionTable.__init__ (L115)
  - FunctionTable.add_function (L119)
  - FunctionTable.collect (L135)
  - check_call (L149)
  - check_source (L192)
  - collect (L203)
  - main (L235)

## ast_visualizer.py

- （定義なし）

## check_syntax.py

- 関数:
  - check_python (L29)
  - check_json (L52)
  - check_shell (L68)
  - check_text (L102)
  - check_file (L133)
  - main (L144)

## collect_patch_logs.py

- 関数:
  - find_candidate_files (L28)
  - load_records (L49)
  - normalize_status (L77)
  - extract_error (L102)
  - main (L111)

## diff_generator.py

- 関数:
  - _split_lines (L25)
  - _count_str (L38)
  - _make_hunk_header (L45)
  - generate_unified_diff (L53)

## diff_generator_test.py

- 関数:
  - generate_unified_diff (L8)
  - _range (L91)
  - _check (L99)
  - main (L108)

## diff_logger.py

- 関数:
  - _now_iso (L22)
  - ensure_log_dir (L26)
  - record_diff_result (L32)
  - read_log (L67)
  - summarize_log (L84)
  - _demo (L102)
  - main (L139)

## diff_normalize.py

- 関数:
  - count_lines (L16)
  - normalize_diff_text (L32)
  - normalize_and_verify (L56)
  - normalize_file (L67)
  - _run_cli (L82)
  - main (L122)

## diff_review_summary.py

- 関数:
  - parse_diff (L15)
  - summarize (L55)
  - render (L78)
  - write_summary (L83)
  - main (L91)

## diff_simulator.py

- 関数:
  - parse_diff (L22)
  - _locate (L63)
  - _locate.matches (L68)
  - apply_diff (L91)
  - simulate (L135)
  - test_apply (L168)
  - main (L206)

## diff_tester.py

- クラス: FunctionDefVisitor (L22)
- 関数:
  - FunctionDefVisitor.__init__ (L25)
  - FunctionDefVisitor.visit_FunctionDef (L29)
  - main (L42)
  - main.norm (L73)

## diff_validator.py

- （定義なし）

## error_analyzer.py

- （定義なし）

## error_finder.py

- 関数:
  - find_location (L21)
  - scan_file (L30)
  - main (L41)

## example_diff.py

- （定義なし）

## extract_funcs.py

- 関数:
  - count_functions (L7)
  - main (L19)

## file_scanner.py

- 関数:
  - _is_target (L23)
  - scan_dir (L28)
  - scan_self (L43)

## file_selector.py

- クラス: missing_hint_count._Visitor (L40)
- 関数:
  - iter_py_files (L16)
  - rel_path (L25)
  - missing_hint_count (L30)
  - missing_hint_count._Visitor.visit_FunctionDef (L41)
  - select_candidates (L56)
  - main (L86)

## file_selector_base.py

- クラス: FileInspection (L87)
- 関数:
  - iter_py_files (L65)
  - normalize_rel (L74)
  - FileInspection.matched (L100)
  - _hint_missing (L104)
  - inspect_file (L125)
  - select_files (L176)
  - run_self_check (L227)
  - main (L289)

## func_stub_generator.py

- 関数:
  - _render_node (L22)
  - _make_func_stub (L27)
  - _is_func (L41)
  - build_stub_source (L45)
  - _render_class_stub (L66)
  - generate_stub (L80)
  - main (L102)
  - _default_stub_name (L114)

## git_error_classifier.py

- 関数:
  - classify_git_error (L101)
  - policy_for (L112)
  - main (L138)

## git_safety_check.py

- 関数:
  - _run_git_status (L22)
  - is_repo_clean (L37)
  - repo_dirty_files (L56)
  - git_safety_exit_code (L64)
  - main (L69)

## git_snapshot.py

- 関数:
  - run_git (L33)
  - collect_state (L44)
  - build_snapshot_text (L62)
  - unique_path (L79)
  - take_snapshot (L90)
  - main (L110)

## git_snapshot_script.py

- 関数:
  - run_git (L40)
  - is_git_repo (L51)
  - sha256_of (L56)
  - file_list (L64)
  - copy_snapshot (L100)
  - stash_snapshot (L151)
  - unique_dest (L168)
  - cmd_save (L179)
  - cmd_list (L214)
  - read_manifest (L237)
  - cmd_compare (L254)
  - build_parser (L302)
  - main (L336)

## golden_diff_match.py

- 関数:
  - parse_diff_lines (L6)
  - compare_diffs (L26)
  - describe (L74)

## health_check_integration_test.py

- 関数:
  - run_script (L29)
  - check (L39)
  - test_file_existence_ok (L51)
  - test_syntax_ok (L61)
  - test_syntax_error (L74)
  - test_syntax_missing_path (L87)
  - main (L98)

## hint_scanner.py

- 関数:
  - read_text (L28)
  - is_effectively_empty (L37)
  - count_hint_gaps (L42)
  - count_functions (L76)
  - check_candidate (L89)
  - scan_candidates (L109)
  - scan_with_reasons (L114)
  - main (L123)

## integrity_checker.py

- 関数:
  - _read_bytes (L29)
  - _file_size (L38)
  - _sha256 (L46)
  - _looks_like_hex_digest (L57)
  - file_sha256 (L70)
  - verify_file (L78)
  - verify (L98)
  - inspect (L107)

## log_analyzer.py

- クラス: LogAnalyzer (L108)
- 関数:
  - classify_json_status (L42)
  - extract_error_from_json (L54)
  - parse_jsonl_line (L63)
  - parse_text_line (L84)
  - LogAnalyzer.__init__ (L111)
  - LogAnalyzer.parse_file (L118)
  - LogAnalyzer.parse_text (L125)
  - LogAnalyzer._consume_line (L131)
  - LogAnalyzer.summary (L148)
  - LogAnalyzer.format_report (L159)
  - default_log_paths (L177)
  - main (L198)

## log_token_usage.py

- 関数:
  - read_env (L12)
  - main (L20)

## loop_detector.py

- （定義なし）

## missing_hints.py

- 関数:
  - iter_python_files (L10)
  - missing_hints_in_tree (L24)
  - scan (L54)
  - default_targets (L70)
  - main (L77)

## patch_branch_committer.py

- 関数:
  - branch_name (L5)
  - resolve_branch (L16)
  - build_commands (L31)
  - main (L67)

## patch_exclude.py

- （定義なし）

## patch_retry_logic_test.py

- クラス: Action (L23), ErrorKind (L29), PatchFailure (L40)
- 関数:
  - classify_failure (L67)
  - decide (L87)
  - run_patch_loop (L114)
  - _check (L137)
  - test_classify (L143)
  - test_decide (L160)
  - test_loop (L184)
  - test_loop.flaky (L188)
  - main (L208)

## patch_simulator.py

- クラス: PatchError (L10)
- 関数:
  - parse_patch (L14)
  - apply_hunks (L43)
  - _context_matches (L86)
  - simulate (L104)

## patch_storage_manager.py

- クラス: PatchStorageManager (L11)
- 関数:
  - PatchStorageManager.__init__ (L14)
  - PatchStorageManager.create_storage_dir (L17)
  - PatchStorageManager.generate_patch_filename (L26)
  - PatchStorageManager.save_patch (L40)
  - PatchStorageManager.list_patches (L52)
  - _selftest (L63)
  - main (L81)

## patch_test.py

- 関数:
  - make_source (L14)
  - make_modified (L25)
  - build_unified_diff (L41)
  - validate_patch_text (L52)
  - apply_with_patch_cmd (L63)
  - apply_with_python (L85)
  - main (L126)

## patch_validator.py

- クラス: PatchError (L29), Hunk (L33), FilePatch (L40)
- 関数:
  - Hunk.__init__ (L34)
  - FilePatch.__init__ (L41)
  - parse_diff (L47)
  - apply_patch_to_source (L137)
  - py_compile_check (L177)
  - resolve_target (L191)
  - validate (L217)
  - main (L264)

## process_logger.py

- （定義なし）

## project_indexer.py

- 関数:
  - should_skip_dir (L17)
  - iter_py_files (L26)
  - extract_definitions (L35)
  - index_project (L57)
  - self_test (L77)
  - main (L132)

## propose_interface.py

- クラス: ProposeInputError (L26)
- 関数:
  - _default_branch (L30)
  - _check_self_base (L36)
  - propose_self_patch (L55)
  - build_arg_parser (L103)
  - main (L131)

## propose_patch_client.py

- クラス: ProposeError (L23), Result (L27)
- 関数:
  - Result.__init__ (L30)
  - Result.ok (L36)
  - default_backend (L40)
  - propose_patch (L51)
  - make_temp_diff_file (L75)
  - main (L83)

## repair_attempt_logger.py

- 関数:
  - log_attempt (L8)

## repair_logger.py

- 関数:
  - now_stamp (L39)
  - today_str (L44)
  - rotate_old_logs (L48)
  - write_daily_log (L75)
  - append_history (L102)
  - next_attempt_id (L110)
  - run_repair (L122)
  - self_test (L171)
  - main (L183)

## repro_check.py

- 関数:
  - read_text (L6)
  - compare_texts (L11)
  - compare_files (L43)
  - format_report (L48)
  - main (L57)

## result_logger.py

- クラス: ResultLogger (L5)
- 関数:
  - ResultLogger.__init__ (L8)
  - ResultLogger.log (L11)
  - ResultLogger.success (L18)
  - ResultLogger.failure (L21)

## run_isolated_test.py

- 関数:
  - _is_excluded (L56)
  - copy_tree (L69)
  - build_env (L97)
  - run_tests (L114)
  - main (L129)

## run_self_patch_pipeline.py

- 関数:
  - _log (L37)
  - _ok (L42)
  - _fail (L46)
  - _first_candidate (L50)
  - stage_target_extraction (L60)
  - stage_syntax_parse (L78)
  - stage_diff_generation (L97)
  - _write_diff (L138)
  - stage_safety_check (L147)
  - stage_diff_validity (L169)
  - stage_commit_command (L186)
  - stage_propose_call (L204)
  - main (L247)
  - _write_log (L305)

## safe_rename.py

- 関数:
  - backup_path_for (L20)
  - validate_target (L25)
  - replace_word (L35)
  - safe_rename (L42)
  - main (L61)

## sandbox_manager.py

- クラス: SandboxError (L42), Sandbox (L52)
- 関数:
  - _new_sandbox_root (L46)
  - Sandbox.path (L67)
  - Sandbox.write (L80)
  - Sandbox.read (L87)
  - Sandbox._write_stamp (L91)
  - Sandbox.cleanup (L99)
  - Sandbox.__enter__ (L111)
  - Sandbox.__exit__ (L114)
  - _copy_tree (L119)
  - _copy_tree.ignored (L127)
  - create_sandbox (L152)
  - managed_sandbox (L205)
  - cleanup_all (L219)
  - _stamp_time (L232)
  - collect_stale (L243)
  - cleanup_stale (L273)
  - resolve_in_workspace (L285)

## scan_typehint_candidates.py

- 関数:
  - extract_args (L28)
  - split_params (L55)
  - is_unannotated (L87)
  - scan_file (L123)
  - iter_py_files (L146)
  - build_report (L154)
  - main (L173)

## secret_scan.py

- 関数:
  - _line_kinds (L38)
  - scan_diff (L59)
  - format_report (L92)
  - scan_file (L103)
  - main (L109)

## self_patch_candidates.py

- 関数:
  - _missing_for_arguments (L38)
  - _missing_for_return (L54)
  - analyze_source (L59)
  - scan_directory (L90)
  - write_json (L109)
  - main (L120)

## analysis/selector.py

- 関数:
  - _annotation_to_str (L7)
  - _collect_all_params (L16)
  - _function_has_full_hints (L28)
  - find_untyped_functions (L39)
  - select_fix_targets (L62)

## learning/ast_type_hint_practice.py

- クラス: TypeHintVisitor (L30)
- 関数:
  - TypeHintVisitor.__init__ (L33)
  - TypeHintVisitor.visit_FunctionDef (L37)
  - TypeHintVisitor._analyze (L43)
  - TypeHintVisitor._row (L62)
  - render_report (L73)
  - main (L86)

## learning/log_stats_extract.py

- 関数:
  - normalize (L39)
  - extract_stats (L47)
  - print_report (L89)
  - selftest (L114)
  - main (L132)

## mock_self/sample_typed.py

- クラス: Counter (L20)
- 関数:
  - add (L5)
  - multiply (L10)
  - describe (L15)
  - Counter.__init__ (L23)
  - Counter.increment (L26)
  - Counter.value (L30)

## mock_self/sample_untyped.py

- クラス: Counter (L20)
- 関数:
  - add (L5)
  - multiply (L10)
  - describe (L15)
  - Counter.__init__ (L23)
  - Counter.increment (L26)
  - Counter.value (L30)

## sandbox_repo/sample.py

- 関数:
  - add (L2)

## scripts/abort_bad_confirm.py

- 関数:
  - main (L8)

## scripts/create_pr.py

- 関数:
  - run (L14)
  - git (L18)
  - changed_files (L22)
  - verify_diff (L35)
  - ensure_ai_branch (L56)
  - print_flow (L64)
  - main (L89)

## scripts/health_check.py

- （定義なし）

## scripts/hint_scan.py

- 関数:
  - _load_stdlib_ast (L8)
  - iter_py_files (L34)
  - has_hints (L42)
  - scan_file (L59)
  - main (L80)

## scripts/interrupt_summary_6h_lite.py

- 関数:
  - days_from_civil (L39)
  - civil_from_days (L50)
  - parse_iso (L64)
  - extract_epoch (L104)
  - classify (L141)
  - jst_str (L154)
  - find_logs (L164)
  - main (L182)

## scripts/log_token_usage.py

- 関数:
  - _read_env_usage (L39)
  - _read_runtime_api (L51)
  - _read_runtime_state (L67)
  - read_usage (L86)
  - append_csv (L95)
  - main (L105)

## scripts/run_autotest.py

- 関数:
  - find_test_files (L23)
  - load_suite (L37)
  - main (L74)

## scripts/summary_last6h.py

- 関数:
  - _strptime_any (L47)
  - parse_timestamp (L56)
  - parse_line (L86)
  - find_log (L112)
  - build_summary (L126)
  - main (L169)

## scripts/syntax_profile_scan.py

- クラス: profile_file.V (L63)
- 関数:
  - collect_files (L18)
  - profile_file (L28)
  - profile_file.V.visit_ClassDef (L64)
  - profile_file.V.visit_FunctionDef (L73)
  - profile_file.V.visit_AsyncFunctionDef (L94)
  - profile_file.V.visit_With (L99)
  - profile_file.V.visit_Try (L103)
  - profile_file.V.visit_ExceptHandler (L107)
  - profile_file.V.visit_ListComp (L111)
  - profile_file.V.visit_DictComp (L115)
  - profile_file.V.visit_SetComp (L119)
  - profile_file.V.visit_GeneratorExp (L123)
  - profile_file.V.visit_JoinedStr (L127)
  - profile_file.V.visit_Lambda (L131)
  - profile_file.V.visit_Global (L135)
  - profile_file.V.visit_Import (L139)
  - profile_file.V.visit_ImportFrom (L143)
  - rel (L155)
  - main (L159)

## scripts/test_result_parser.py

- 関数:
  - classify (L18)
  - main (L44)

## self/impact_scan.py

- 関数:
  - scan_tree (L15)
  - parse_file (L30)
  - parse_file.module_level (L51)
  - resolve_relative (L97)
  - module_name_for (L110)
  - build_graph (L124)
  - resolve_module (L155)
  - impact_of (L168)
  - rel (L189)
  - report (L196)
  - self_test (L262)
  - main (L313)

## self/rollback_check.py

- 関数:
  - issue (L29)
  - is_binary (L33)
  - find_residue (L45)
  - scan_conflict_markers (L55)
  - scan_python_syntax (L74)
  - scan_files (L94)
  - run_git (L117)
  - find_repo_root (L126)
  - git_checks (L133)
  - check_empty_modified (L164)
  - scan (L183)
  - print_report (L216)
  - self_test (L228)
  - main (L258)

## self/sandbox_run.py

- クラス: _QuietStdout (L210)
- 関数:
  - snapshot (L13)
  - compare (L29)
  - format_report (L48)
  - find_shell (L64)
  - run_command (L76)
  - sandbox_run (L103)
  - make_sample_tree (L114)
  - self_test (L123)
  - _QuietStdout.write (L213)
  - _QuietStdout.flush (L216)
  - main (L220)

## self/validate_result.py

- クラス: Validator (L21)
- 関数:
  - Validator.__init__ (L22)
  - Validator.err (L25)
  - Validator.is_num (L28)
  - Validator.is_int (L31)
  - Validator.is_iso (L34)
  - Validator.req (L37)
  - Validator.no_extra (L46)
  - load_single_schema_allowed (L53)
  - validate_single (L73)
  - validate_multi (L156)
  - detect_format (L297)
  - find_default_target (L305)
  - main (L312)

## self/app/src/main/assets/probe/self_diff.py

- 関数:
  - included (L26)
  - base_files (L30)
  - work_files (L41)
  - text (L54)
  - main (L61)

## self/app/src/main/assets/probe/self_unpack.py

- 関数:
  - included (L27)

## self/app/src/main/assets/probe/world_probe.py

- 関数:
  - walk (L50)
  - norm_hash (L57)
  - const_only (L62)
  - analyze (L77)
  - graph (L118)
  - reach (L133)
  - run_entries (L144)
  - main (L171)

## self/app/src/main/assets/probe/ws_tidy.py

- 関数:
  - purge_archive (L17)
  - disposable (L33)
  - files (L37)
  - main (L53)

## self/scripts/standardize_patch_error_log.py

- クラス: PatchError (L88), StandardizedLog (L105)
- 関数:
  - PatchError.to_dict (L100)
  - StandardizedLog.to_dict (L114)
  - StandardizedLog.to_json (L119)
  - classify (L125)
  - _first_int (L133)
  - parse_line (L143)
  - _make_error (L178)
  - parse_log_text (L194)
  - render_text (L215)
  - analyze_lines (L232)
  - _demo (L236)
  - main (L249)

## tests/test_health_check.py

- クラス: TestFileCheck (L33), TestSyntaxCheck (L62), TestIntegratedHealthCheck (L99)
- 関数:
  - TestFileCheck.test_empty_dir_reports_all_missing (L36)
  - TestFileCheck.test_partial_dir_reports_only_missing (L41)
  - TestFileCheck.test_no_missing_when_all_present (L50)
  - TestSyntaxCheck.test_broken_file_detected (L65)
  - TestSyntaxCheck.test_good_file_passes (L79)
  - TestSyntaxCheck.test_find_py_files_collects_temp_files (L89)
  - TestIntegratedHealthCheck._run_main (L102)
  - TestIntegratedHealthCheck.test_missing_files_reported_as_ng (L108)
  - TestIntegratedHealthCheck.test_syntax_error_reported_as_ng (L117)
  - TestIntegratedHealthCheck.test_all_good_reports_ok (L129)

## tests/test_resolve_path.py

- クラス: ResolvePathTest (L44)
- 関数:
  - _find_resolve_path_file (L9)
  - _load_resolve_path (L32)
  - ResolvePathTest.test_absolute_path_unchanged (L45)
  - ResolvePathTest.test_relative_path_joined_with_base (L48)
  - ResolvePathTest.test_dotdot_normalized (L52)
  - ResolvePathTest.test_dot_normalized (L56)
  - ResolvePathTest.test_base_defaults_to_cwd (L60)
  - ResolvePathTest.test_tilde_expanded (L64)
  - ResolvePathTest.test_base_relative_to_cwd (L69)
  - ResolvePathTest.test_none_raises (L74)
  - ResolvePathTest.test_pathlike_accepted (L78)

## tests/test_self_patch_candidates.py

- クラス: TestAnalyzeSource (L28), TestCliEndToEnd (L61)
- 関数:
  - TestAnalyzeSource.test_missing_both_sides_reported (L31)
  - TestAnalyzeSource.test_fully_annotated_function_ignored (L40)
  - TestAnalyzeSource.test_method_self_excluded (L45)
  - TestAnalyzeSource.test_missing_return_only (L50)
  - TestAnalyzeSource.test_syntax_error_skipped (L56)
  - TestCliEndToEnd.test_one_missing_function_produces_one_json_entry (L64)
  - TestCliEndToEnd.test_missing_root_directory_exits_nonzero (L85)

