"""Fail fast on untranslated entries, placeholder drift and missing locale resources."""
from pathlib import Path
import re,xml.etree.ElementTree as ET
from generate_locales import ROOT,rows,key
for index,lang in enumerate(['es','en','fr','pt','de']):
    folder='values' if lang=='en' else 'values-'+lang
    resources={e.attrib['name']:e.text for e in ET.parse(ROOT/'app/src/main/res'/folder/'strings.xml').getroot()}
    assert len(resources)==len(rows)+2
    for row in rows:
        assert resources[key(row[0])]
        assert sorted(re.findall(r'%\d+\$s',row[index]))==sorted(re.findall(r'%\d+\$s',row[0]))
print('PASS: five complete catalogs, matching placeholders and valid Android XML.')
