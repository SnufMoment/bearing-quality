"""Метрики качества процедурного кода без внешних зависимостей.

Считает: число функций и строк, цикломатическую сложность функций
(по числу ветвлений, как в методе Мак-Кейба), длину строк (PEP 8),
наличие строк документации (PEP 257) и покрытие строк тестами
(трассировка sys.settrace при запуске набора unittest).

Запуск: python3 tools/metrics.py python/bearing_quality.py
"""

import ast
import sys
import unittest
from pathlib import Path

BRANCH_NODES = (ast.If, ast.For, ast.While, ast.ExceptHandler,
                ast.With, ast.IfExp, ast.comprehension, ast.Assert)


def complexity(func):
    """Цикломатическая сложность: 1 + число точек ветвления."""
    result = 1
    for node in ast.walk(func):
        if isinstance(node, BRANCH_NODES):
            result += 1
        elif isinstance(node, ast.BoolOp):
            result += len(node.values) - 1
    return result


def executable_lines(tree):
    """Номера строк с исполняемыми операторами (без docstring)."""
    lines = set()
    for node in ast.walk(tree):
        if isinstance(node, ast.stmt):
            if (isinstance(node, ast.Expr)
                    and isinstance(node.value, ast.Constant)
                    and isinstance(node.value.value, str)):
                continue
            lines.add(node.lineno)
    return lines


def measure_coverage(path):
    """Запускает тесты и возвращает множество выполненных строк."""
    target = str(path.resolve())
    hit = set()

    def tracer(frame, event, _arg):
        if frame.f_code.co_filename == target and event == "line":
            hit.add(frame.f_lineno)
        return tracer

    sys.path.insert(0, str(path.parent))
    sys.settrace(tracer)
    suite = unittest.defaultTestLoader.discover(str(path.parent))
    result = unittest.TextTestRunner(verbosity=0).run(suite)
    sys.settrace(None)
    return hit, result


def main():
    """Печатает метрики для указанного модуля."""
    path = Path(sys.argv[1])
    source = path.read_text(encoding="utf-8")
    tree = ast.parse(source)
    funcs = [n for n in ast.walk(tree) if isinstance(n, ast.FunctionDef)]
    cc = sorted(((complexity(f), f.name) for f in funcs), reverse=True)
    lines = source.splitlines()
    long_lines = [i + 1 for i, s in enumerate(lines) if len(s) > 79]
    no_doc = [f.name for f in funcs if ast.get_docstring(f) is None]
    code_lines = [s for s in lines if s.strip()
                  and not s.strip().startswith("#")]
    executable = executable_lines(tree)
    # функция main() и блок запуска проверяются демонстрационным
    # сценарием и исключаются из расчёта покрытия
    for node in tree.body:
        if (isinstance(node, ast.FunctionDef) and node.name == "main"
                or isinstance(node, ast.If)):
            executable -= set(range(node.lineno, node.end_lineno + 1))
    hit, result = measure_coverage(path)
    covered = executable & hit
    print(f"функций: {len(funcs)}; строк всего: {len(lines)}; "
          f"непустых строк кода: {len(code_lines)}")
    print(f"средняя цикломатическая сложность: "
          f"{sum(c for c, _ in cc) / len(cc):.2f}")
    print("наибольшая сложность:", cc[:5])
    print(f"строк длиннее 79 символов: {len(long_lines)}")
    print(f"функций без строки документации: {len(no_doc)} {no_doc}")
    print(f"тестов: {result.testsRun}, ошибок: {len(result.errors)}, "
          f"отказов: {len(result.failures)}")
    print(f"покрытие строк: {len(covered)}/{len(executable)} = "
          f"{len(covered) / len(executable):.1%}")
    missed = sorted(executable - hit)
    print("непокрытые строки:", missed)


if __name__ == "__main__":
    main()
