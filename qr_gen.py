import qrcode
import sys

# Force UTF-8 encoding for Windows terminals
if sys.stdout.encoding.lower() != 'utf-8':
    sys.stdout.reconfigure(encoding='utf-8')

def generate_qr(url):
    qr = qrcode.QRCode(version=1, box_size=1, border=2)
    qr.add_data(url)
    qr.make(fit=True)
    
    # Generate an ASCII art representation of the QR code using block elements
    qr_matrix = qr.get_matrix()
    
    ascii_qr = ""
    for r in range(0, len(qr_matrix), 2):
        for c in range(len(qr_matrix[r])):
            top = qr_matrix[r][c]
            # Handle odd number of rows
            bottom = qr_matrix[r+1][c] if r+1 < len(qr_matrix) else False
            
            if top and bottom:
                ascii_qr += "\u2588" # Full block
            elif top and not bottom:
                ascii_qr += "\u2580" # Upper half block
            elif not top and bottom:
                ascii_qr += "\u2584" # Lower half block
            else:
                ascii_qr += " "      # Space
                
        ascii_qr += "\n"
        
    print("\u001B[37m" + ascii_qr + "\u001B[0m") # White text

if __name__ == "__main__":
    if len(sys.argv) > 1:
        generate_qr(sys.argv[1])
    else:
        print("Usage: python qr_gen.py <URL>")
