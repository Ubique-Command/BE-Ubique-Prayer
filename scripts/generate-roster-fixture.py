#!/usr/bin/env python3
"""Generate repeatable SYNTHETIC members from a local cell-list SQL; never reads real member data."""
import argparse
from pathlib import Path
import re


def quote(value):
    return "'" + value.replace("'", "''") + "'"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--cells', type=Path, required=True)
    parser.add_argument('--output', type=Path, default=Path('.local/roster-fixture.sql'))
    args = parser.parse_args()
    cells = re.findall(r"\((\d+),\s*'((?:[^']|'')*)'\)", args.cells.read_text())
    if not cells:
        parser.error('No (row_no, cell name) VALUES found')
    unique = {}
    for row, name in cells:
        unique.setdefault(name.replace("''", "'"), int(row))
    statements = ['-- SYNTHETIC local-only roster. No real member names or phones.','BEGIN;']
    for name, row in unique.items():
        category = 'S' if name == '유비크' else {1:'A',2:'B',0:'C'}[row % 3]
        cell = quote(name)
        statements.append(f"INSERT INTO community_units(unit_type,name,cell_category,status) SELECT 'CELL',{cell},'{category}','ACTIVE' WHERE NOT EXISTS (SELECT 1 FROM community_units WHERE unit_type='CELL' AND name={cell} AND status='ACTIVE');")
        for j in range(1,4):
            key = f'synthetic-roster-{row:03}-{j}'
            member = f'테스트사용자{row:03}{j}'
            phone = f'0100000{row:03}{j}'
            gender = 'MALE' if j % 2 else 'FEMALE'
            statements.append(f"INSERT INTO users_temp(import_key,name,birth,phone_number,gender) VALUES ({quote(key)},{quote(member)},DATE '2000-01-{j:02}',{quote(phone)},'{gender}') ON CONFLICT (import_key) DO NOTHING;")
            statements.append(f"INSERT INTO unit_memberships_temp(temp_user_id,unit_id) SELECT t.temp_user_id,u.unit_id FROM users_temp t CROSS JOIN community_units u WHERE t.import_key={quote(key)} AND u.name={cell} AND u.unit_type='CELL' AND u.status='ACTIVE' ON CONFLICT DO NOTHING;")
            if j == 1:
                statements.append(f"INSERT INTO user_roles_tmp(temp_user_id,unit_id,role_id) SELECT m.temp_user_id,m.unit_id,r.role_id FROM unit_memberships_temp m JOIN users_temp t ON t.temp_user_id=m.temp_user_id CROSS JOIN roles r WHERE t.import_key={quote(key)} AND r.code='CELL_LEADER' ON CONFLICT DO NOTHING;")
    statements.append('COMMIT;')
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text('\n'.join(statements)+'\n')
    args.output.chmod(0o600)
    print(f'Generated {len(unique)} cells / {len(unique)*3} synthetic members into {args.output}')

if __name__ == '__main__':
    main()
