# Rewrites AndroidX / Material references to Support Library 25.4.0 equivalents (API 9+).
# Usage: python androidx2support.py <dir>...   (rewrites .java and .xml in place)
# Only 1:1 renames live here; APIs missing from 25.4.0 are ported by hand.
import os, re, sys

MAP = [
    # our own minimal Activity Result API (compat/result)
    ('androidx.activity.result.contract.', 'ru.playsoftware.j2meloader.compat.result.'),
    ('androidx.activity.result.', 'ru.playsoftware.j2meloader.compat.result.'),
    ('androidx.recyclerview.widget.ListAdapter', 'ru.playsoftware.j2meloader.compat.recyclerview.ListAdapter'),
    ('androidx.recyclerview.widget.DiffUtil', 'ru.playsoftware.j2meloader.compat.recyclerview.DiffUtil'),
    ('androidx.annotation.', 'android.support.annotation.'),
    ('androidx.appcompat.R', 'android.support.v7.appcompat.R'),
    ('androidx.appcompat.app.', 'android.support.v7.app.'),
    ('androidx.appcompat.view.', 'android.support.v7.view.'),
    ('androidx.appcompat.widget.', 'android.support.v7.widget.'),
    ('androidx.appcompat.content.res.', 'android.support.v7.content.res.'),
    ('androidx.collection.', 'android.support.v4.util.'),
    ('androidx.constraintlayout.widget.', 'android.support.constraint.'),
    ('androidx.core.app.', 'android.support.v4.app.'),
    ('androidx.core.content.', 'android.support.v4.content.'),
    ('androidx.core.graphics.drawable.', 'android.support.v4.graphics.drawable.'),
    ('androidx.core.view.', 'android.support.v4.view.'),
    ('androidx.core.widget.', 'android.support.v4.widget.'),
    ('androidx.core.util.', 'android.support.v4.util.'),
    ('androidx.core.os.', 'android.support.v4.os.'),
    ('androidx.fragment.app.', 'android.support.v4.app.'),
    ('androidx.preference.', 'android.support.v7.preference.'),
    ('androidx.recyclerview.widget.', 'android.support.v7.widget.'),
    ('com.google.android.material.floatingactionbutton.', 'android.support.design.widget.'),
    # SwitchCompat 25.x needs android.util.Property (API 14): checkboxes instead
    ('com.google.android.material.switchmaterial.SwitchMaterial', 'android.support.v7.widget.AppCompatCheckBox'),
    ('androidx.appcompat.widget.SwitchCompat', 'android.support.v7.widget.AppCompatCheckBox'),
    ('android.support.v7.widget.SwitchCompat', 'android.support.v7.widget.AppCompatCheckBox'),
]
WORDS = [
    (r'\b(SwitchMaterial|SwitchCompat)\b', 'AppCompatCheckBox'),
    (r'\bSwitchPreferenceCompat\b', 'CheckBoxPreference'),
    # Fragment API of fragment 1.x -> support 25.4.0 (no require*() helpers)
    (r'\brequireActivity\(\)', 'getActivity()'),
    (r'\brequireContext\(\)', 'getContext()'),
    (r'\brequireArguments\(\)', 'getArguments()'),
    (r'\bgetParentFragmentManager\(\)', 'getFragmentManager()'),
    # XML attributes missing from support 25.4.0
    (r'app:drawableStartCompat=', 'android:drawableLeft='),
    (r'app:drawableEndCompat=', 'android:drawableRight='),
    (r'\r?\n[ \t]*app:(tooltipText|iconTint)="[^"]*"', ''),
    (r'app:useSimpleSummaryProvider="true"', 'android:summary="%s"'),
    (r'<Space\b', '<android.support.v4.widget.Space'),  # android.widget.Space is API 14
    (r'</Space>', '</android.support.v4.widget.Space>'),
    # platform theme attrs newer than API 10 -> AppCompat's copies
    (r'\?android:(attr/)?(selectableItemBackground|listPreferredItemHeightSmall|textAppearanceListItemSmall|'
     r'listPreferredItemPaddingLeft|listPreferredItemPaddingRight|buttonBarStyle|buttonBarButtonStyle)\b', r'?attr/\2'),
    (r'\?(attr/)?listPreferredItemPaddingStart', '?listPreferredItemPaddingLeft'),
    (r'\?(attr/)?listPreferredItemPaddingEnd', '?listPreferredItemPaddingRight'),
]


def convert(text):
    for a, b in MAP:
        text = text.replace(a, b)
    for a, b in WORDS:
        text = re.sub(a, b, text)
    return text


assert convert('import androidx.fragment.app.DialogFragment;') == 'import android.support.v4.app.DialogFragment;'
assert convert('SwitchMaterial s') == 'AppCompatCheckBox s'
assert convert('<androidx.appcompat.widget.SwitchCompat') == '<android.support.v7.widget.AppCompatCheckBox'
assert convert('<SwitchPreferenceCompat') == '<CheckBoxPreference'
assert convert('a="?android:attr/buttonBarStyle"') == 'a="?attr/buttonBarStyle"'
assert convert('new Builder(requireActivity())') == 'new Builder(getActivity())'
assert convert('<a\r\n  app:tooltipText="x" />\r\n') == '<a />\r\n'

if __name__ == '__main__':
    for root in sys.argv[1:]:
        for d, _, files in os.walk(root):
            for f in files:
                if not f.endswith(('.java', '.xml')):
                    continue
                p = os.path.join(d, f)
                with open(p, encoding='utf-8', newline='') as fh:
                    s = fh.read()
                n = convert(s)
                if n != s:
                    with open(p, 'w', encoding='utf-8', newline='') as fh:
                        fh.write(n)
                    print(p)
