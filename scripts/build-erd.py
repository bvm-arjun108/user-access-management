"""Regenerate the complete editable ER diagram from the SQL initialization file."""
from pathlib import Path
import re
import xml.etree.ElementTree as E

ROOT=Path(__file__).resolve().parents[1]
ddl=(ROOT/'ddl/01_create_schema.sql').read_text()
tables={}
for name,body in re.findall(r'CREATE TABLE(?: IF NOT EXISTS)? pharos_uam\.(\w+) \((.*?)\n\);',ddl,re.S):
    fields=[]
    for line in body.splitlines():
        found=re.match(r'\s+(\w+)\s+(TEXT|UUID|TIMESTAMPTZ|DATE|BOOLEAN|JSONB)\b(.*)',line)
        if found:
            column,datatype,rest=found.groups()
            fields.append((column,datatype.lower(),'NOT NULL' not in rest and 'PRIMARY KEY' not in rest))
    tables[name]=fields
assert set(tables)=={'employee','ipass_role','employee_role_assignment','audit_event'}

mx=E.Element('mxfile',host='app.diagrams.net',version='30.0.4')
diagram=E.SubElement(mx,'diagram',id='pharos-uam',name='UAM physical schema')
graph=E.SubElement(diagram,'mxGraphModel',dx='2200',dy='1450',grid='0',page='0',pageWidth='2200',pageHeight='1450',background='#FFFFFF',shadow='0')
root=E.SubElement(graph,'root')
E.SubElement(root,'mxCell',id='0');E.SubElement(root,'mxCell',id='1',parent='0')
counter=0
def cell(value,x,y,w,h,style='',parent='1',key=None):
    global counter
    counter+=1
    key=key or 'n'+str(counter)
    node=E.SubElement(root,'mxCell',id=key,value=value,vertex='1',parent=parent,style=style)
    E.SubElement(node,'mxGeometry',x=str(x),y=str(y),width=str(w),height=str(h),attrib={'as':'geometry'})
    return key
def text(value,x,y,w,h,size=14,color='#263342',bold=False,parent='1',align='left'):
    return cell(value,x,y,w,h,f'text;html=0;align={align};verticalAlign=middle;spacing=0;fontFamily=Helvetica;fontSize={size};fontColor={color};fontStyle={1 if bold else 0};',parent)

cell('',50,35,2100,6,'fillColor=#FFDD00;strokeColor=none;')
text('PHAROS / USER ACCESS MANAGEMENT',50,58,1400,25,13,'#576677',True)
text('Account lifecycle & audit',50,98,1400,58,40,'#142E46',True)
text('Current accounts and roles, with immutable evidence of every applied change.',50,160,1750,30,18,'#66798B')
text('POSTGRESQL 16 · pharos_uam',1630,66,520,24,14,'#66798B',align='right')
text(f'4 TABLES / {sum(map(len,tables.values()))} COLUMNS / 2 FOREIGN KEYS',1600,106,550,25,14,'#66798B',align='right')

positions={
 'employee':(50,240,600,'#233A54','Current employee profile & access status'),
 'ipass_role':(820,240,560,'#176B73','Shared role definition supplied by iPass'),
 'employee_role_assignment':(820,730,560,'#226B58','Current approved access only'),
 'audit_event':(1550,240,600,'#8A612C','Retained evidence · internal read access'),
}
rowkeys={}
for index,(table,(x,y,w,color,subtitle)) in enumerate(positions.items(),1):
    columns=tables[table];height=88+len(columns)*28
    group=cell('',x,y,w,height,'rounded=0;fillColor=#FFFFFF;strokeColor=#DCE3E9;strokeWidth=1;',key=table)
    cell('',0,0,w,58,f'fillColor={color};strokeColor=none;',group)
    text(f'{index:02}',16,10,36,34,17,'#FFFFFF',True,group)
    text(table,58,7,w-70,27,19,'#FFFFFF',True,group)
    text(subtitle,58,33,w-70,18,11,'#E9F1F7',parent=group)
    cell('',0,58,w,30,'fillColor=#F1F5F8;strokeColor=none;',group)
    for title,offset,width in [('KEY',12,57),('COLUMN',82,w-280),('TYPE',w-182,123),('NULL',w-54,47)]:
        text(title,offset,62,width,22,10,'#66798B',True,group)
    for row,(column,datatype,nullable) in enumerate(columns):
        pk=(table=='employee' and column=='employee_id') or (table=='ipass_role' and column=='entitlement_value') or (table=='audit_event' and column=='event_id')
        fk=table=='employee_role_assignment' and column in ['employee_id','entitlement_value']
        unique=table=='employee' and column in ['okta_account_id','account_lifecycle_id']
        yy=88+28*row
        rowkey=table+'_'+column
        rowkeys[(table,column)]=(rowkey,x,y+yy+14,w)
        shade='#FFF7DF' if pk else '#EDF7F3' if fk else '#FFFFFF' if row%2 else '#F8FAFC'
        cell('',0,yy,w,28,f'fillColor={shade};strokeColor=#E8EDF1;strokeWidth=0.5;',group,key=rowkey)
        label='PK/FK' if fk else 'PK' if pk else 'UQ' if unique else ''
        text(label,12,yy,62,28,10,'#8A612C' if pk else '#226B58' if fk else '#66798B',True,group)
        text(column,82,yy,w-270,28,14,'#263342',pk,group)
        text(datatype,w-182,yy,123,28,12,'#66798B',parent=group)
        text('yes' if nullable else '—',w-54,yy,47,28,12,'#66798B',parent=group,align='center')

def edge(source,target,label,route,color,exit_x,entry_x):
    global counter
    counter+=1
    cellnode=E.SubElement(root,'mxCell',id='e'+str(counter),value=label,edge='1',parent='1',source=rowkeys[source][0],target=rowkeys[target][0],style=f'edgeStyle=orthogonalEdgeStyle;rounded=1;arcSize=12;html=0;strokeColor={color};strokeWidth=2;startArrow=ERzeroToMany;startFill=0;endArrow=ERmandOne;endFill=0;fontFamily=Helvetica;fontSize=13;fontColor={color};labelBackgroundColor=#FFFFFF;exitX={exit_x};exitY=0.5;exitPerimeter=0;entryX={entry_x};entryY=0.5;entryPerimeter=0;')
    geom=E.SubElement(cellnode,'mxGeometry',relative='1',attrib={'as':'geometry'})
    points=E.SubElement(geom,'Array',attrib={'as':'points'})
    for xx,yy in route:E.SubElement(points,'mxPoint',x=str(xx),y=str(yy))

sy=rowkeys[('employee_role_assignment','employee_id')][2];ty=rowkeys[('employee','employee_id')][2]
edge(('employee_role_assignment','employee_id'),('employee','employee_id'),'employee',[(735,sy),(735,ty)],'#176B73',0,1)
sy=rowkeys[('employee_role_assignment','entitlement_value')][2];ty=rowkeys[('ipass_role','entitlement_value')][2]
edge(('employee_role_assignment','entitlement_value'),('ipass_role','entitlement_value'),'role',[(1460,sy),(1460,ty)],'#66509B',1,1)

def note(title,lines,x,y,w):
    text(title,x,y,w,28,14,'#233A54',True)
    for i,line in enumerate(lines):text(line,x,y+38+29*i,w,28,13,'#576B7C')
note('CARDINALITY',[
 'Employee 1 → 0..* current role assignments.',
 'Role 1 → 0..* current role assignments.',
 'Each assignment belongs to exactly one employee and one role.',
 'Composite PK prevents duplicate employee + role assignments.',
 'Both FKs use ON DELETE RESTRICT.',
],820,960,670)
note('AUDIT IS INDEPENDENT OF CURRENT STATE',[
 'No FK to employee, role or assignment: history survives deletion.',
 'before_snapshot / after_snapshot contain the full account and roles.',
 'Create: before = null. Terminate: after = null.',
 'Rehire: same employee_id, a fresh account_lifecycle_id.',
 'Audit and business changes commit in the same transaction.',
 'Append-only trigger rejects audit row UPDATE and DELETE.',
],1550,710,630)
note('SOURCE TIMES & ENVIRONMENT',[
 'effective_at = original supplied change time; nullable if unknown.',
 'processed_at = Pharos processing time, recorded in UTC.',
 'env is nullable, database-only, and is never inferred.',
 'Manager fields are source data, not employee foreign keys.',
],1550,1010,630)
footer=max(positions['employee'][1]+88+len(tables['employee'])*28+60,1280)
cell('',50,footer,2100,1,'fillColor=#DCE3E9;strokeColor=none;')
text('PK Primary key    FK Foreign key    UQ Unique    NULL — Required / yes Nullable',50,footer+16,1500,25,12,'#66798B')
text('SCHEMA SOURCE: ddl/01_create_schema.sql',50,footer+49,2000,24,11,'#66798B')
E.indent(mx)
(ROOT/'docs/pharos-uam.drawio').write_bytes(E.tostring(mx,encoding='utf-8',xml_declaration=True))
print(f'Generated 4 tables, {sum(map(len,tables.values()))} fields and 2 accurate FK connections.')
