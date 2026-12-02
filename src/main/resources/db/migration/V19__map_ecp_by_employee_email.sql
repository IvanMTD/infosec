-- ЭЦП: дозаполняем подразделение по email владельца из справочника сотрудников.
-- В V17 сопоставление шло только с implementer, а владельцы сертификатов — сотрудники.
UPDATE ecp_certificate c
SET org_unit_id = e.org_unit_id
FROM employee e
WHERE c.org_unit_id IS NULL
  AND c.email IS NOT NULL
  AND lower(c.email) = lower(e.email)
  AND e.org_unit_id IS NOT NULL;
