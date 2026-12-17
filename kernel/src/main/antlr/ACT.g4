grammar ACT;

@parser::members {
    private boolean returnsValue() {
        for (var node = getContext(); node != null; node = node.getParent()) {
            if (node instanceof FunctionDeclarationContext fn) return fn.dataType() != null;
        }
        return false;
    }
}

act
    : (functionDeclaration | libraryImport)* declaration (functionDeclaration | libraryImport)* EOF
    | library EOF
    ;

library
    : 'lib' '{' functionDeclaration* '}'
    ;

libraryImport
    : 'import' '(' STRING ')'
    ;

functionDeclaration
    : (dataType | 'void') IDENTIFIER '(' (parameter (',' parameter)*)? ')' block
    ;

parameter
    : dataType IDENTIFIER
    ;

declaration
    : 'scene' '{' (variableDeclaration | libraryImport | functionDeclaration | event)* '}' # SceneDeclaration
    | 'actor' '{' (variableDeclaration | libraryImport | functionDeclaration | event)* '}' # ActorDeclaration
    | 'boundary' boundaryOptions?
        '{' (variableDeclaration | libraryImport | functionDeclaration | event)* '}'     # BoundaryDeclaration
    | 'light' '{' (variableDeclaration | libraryImport | functionDeclaration | event)* '}' # LightDeclaration
    ;

boundaryOptions
    : '('
        edgeType=IDENTIFIER ','
        appearanceType=IDENTIFIER ','
        collisionType=IDENTIFIER
      ')'
    ;

variableDeclaration
    : dataType IDENTIFIER ('=' initializer)?
    ;

initializer
    : scalar=literal
    | 'vec3' '(' components+=literal ',' components+=literal ',' components+=literal ')'
    ;

dataType
    : 'int'
    | 'double'
    | 'boolean'
    | 'string'
    | 'vec3'
    ;

event
    : 'onStart' block   # OnStart
    | 'onStep' block    # OnStep
    | 'onKeyPressed' '(' STRING ')' block   # OnKeyPressed
    | 'onKeyReleased' '(' STRING ')' block  # OnKeyReleased
    | 'onReceive' '(' expression ')' block  # OnReceive
    ;

statement
    : call  # CallStatement
    | dataType IDENTIFIER ('=' expression)? # LocalDeclaration
    | 'return' ({returnsValue()}? expression | {!returnsValue()}?) # ReturnStatement
    | IDENTIFIER '=' expression # Assignment
    | 'repeat' '(' expression ')' block     # Repeat
    | 'repeatUntil' '(' expression ')' block    # RepeatUntil
    | 'if' '(' expression ')' block
        ('else' block)? # Condition
    ;

block
    : '{' statement* '}'
    ;

call
    : name=(IDENTIFIER | 'vec3') '(' arguments? ')'
    ;

arguments
    : expression (',' expression)*
    ;

expression
    : literal                                   # LiteralExpression
    | IDENTIFIER                                # VariableExpression
    | call                                      # CallExpression
    | '(' expression ')'                        # ParenthesizedExpression
    | '!' expression                            # NotExpression
    | expression op=('*' | '/' | '%') expression # BinaryExpression
    | expression op=('+' | '-') expression      # BinaryExpression
    | expression op=('>' | '>=' | '<' | '<=') expression # BinaryExpression
    | expression op=('==' | '!=') expression    # BinaryExpression
    | expression op='&&' expression             # BinaryExpression
    | expression op='||' expression             # BinaryExpression
    ;

literal
    : '-'? INTEGER
    | '-'? DECIMAL
    | STRING
    | BOOLEAN
    ;

INTEGER
    : [0-9]+
    ;

DECIMAL
    : [0-9]+ '.' [0-9]+
    ;

BOOLEAN
    : 'true'
    | 'false'
    ;
STRING
    : '"' (
        '\\' ('"' | '\\' | 'n' | 'r' | 't' | 'b' | 'f')
        | ~["\\\r\n]
    )* '"'
    ;

IDENTIFIER
    : [a-zA-Z_] [a-zA-Z_0-9]*
    ;

COMMENT
    : '//' ~[\r\n]* -> skip
    ;

WS
    : [ \t\r\n]+ -> skip
    ;
