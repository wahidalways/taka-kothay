# Writes screens.js, the prototype's screen list, from each page's state buttons. Run again after adding a state.
import re, json, html
PAGES = [('02-first-open', 'First open'), ('home-b-instrument', 'Home'), ('03-entries', 'Entries'), ('04-entry-detail', 'Entry detail'),
         ('05-add-cash', 'Add cash'), ('06-home-more', 'More from Home'), ('07-plan', 'Plan'), ('08-people', 'People'),
         ('09-settings', 'Settings'), ('10-widget-notifications', 'Widget and notifications'),
         ('11-cycle-report', 'PDF and picture samples')]
out = []
for page, title in PAGES:
    s = open(page + '.html', encoding='utf-8').read()
    states = [(v, html.unescape(re.sub(r'<[^>]+>', '', l)).strip()) for v, l in re.findall(r'<button data-s="([^"]+)"[^>]*>(.*?)</button>', s)]
    out.append({'page': page, 'title': title, 'states': states})
open('screens.js', 'w', encoding='utf-8', newline='').write('// Made by screens.py from each page\'s state buttons: the prototype\'s screen list\nwindow.SCREENS = ' + json.dumps(out, ensure_ascii=False, indent=1) + ';\n')
print(sum(len(p['states']) for p in out), 'screens')
for p in out: print(p['page'], [v for v, _ in p['states']])
